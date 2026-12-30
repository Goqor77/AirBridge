using System.Buffers.Binary;
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using System.Threading.Channels;
using NAudio.Wave;

namespace AirBridgePC;
static class Program {
    [STAThread] static void Main() { ApplicationConfiguration.Initialize(); Application.Run(new SenderForm()); }
}
sealed class SenderForm : Form {
    readonly TextBox address = new(){PlaceholderText="192.168.1.105"}, code = new(){PlaceholderText="32 hexadecimal characters",UseSystemPasswordChar=true};
    readonly ComboBox quality = new(){DropDownStyle=ComboBoxStyle.DropDownList};
    readonly CheckBox audio = new(){Text="Share system audio (experimental)",AutoSize=true};
    readonly Label status = new(){Text="Ready to connect",AutoSize=true};
    readonly Button start = new(){Text="Start sharing",AutoSize=true}, stop = new(){Text="Stop",AutoSize=true,Enabled=false};
    CancellationTokenSource? session;
    public SenderForm(){
        Text="AirBridge PC · Hamato Yoshi"; ClientSize=new Size(660,475); MinimumSize=new Size(580,480); StartPosition=FormStartPosition.CenterScreen;
        BackColor=Color.FromArgb(12,16,23); ForeColor=Color.White; Font=new Font("Segoe UI",11); AutoScaleMode=AutoScaleMode.Dpi;
        var panel=new TableLayoutPanel(){Dock=DockStyle.Fill,Padding=new Padding(28),ColumnCount=1,AutoScroll=true,BackColor=BackColor};
        panel.Controls.Add(new Label(){Text="AirBridge PC",Font=new Font("Segoe UI",26,FontStyle.Bold),AutoSize=true,ForeColor=Color.LightSkyBlue});
        panel.Controls.Add(new Label(){Text="Encrypted screen sharing · 3.1.0 Preview",AutoSize=true,Margin=new Padding(0,0,0,18)});
        void Field(string name,Control c){panel.Controls.Add(new Label(){Text=name,AutoSize=true});c.Width=480;c.Margin=new Padding(0,4,0,12);panel.Controls.Add(c);}
        Field("TV IPv4 address",address); Field("One-time code from TV",code);
        quality.Items.AddRange(new object[]{"Lite · 640 px / 5 FPS","Balanced · 960 px / 10 FPS","Quality · 1280 px / 12 FPS"});quality.SelectedIndex=1;Field("Quality",quality);panel.Controls.Add(audio);
        var buttons=new FlowLayoutPanel(){AutoSize=true,Margin=new Padding(0,14,0,6)};buttons.Controls.Add(start);buttons.Controls.Add(stop);panel.Controls.Add(buttons);panel.Controls.Add(status);
        panel.Controls.Add(new Label(){Text="Shares the entire primary screen. Close private windows first.",AutoSize=true,ForeColor=Color.LightGray});Controls.Add(panel);
        start.BackColor=Color.LightSkyBlue;start.ForeColor=Color.FromArgb(12,16,23);start.FlatStyle=FlatStyle.Flat;stop.FlatStyle=FlatStyle.Flat;stop.ForeColor=Color.White;
        start.Click+=async (_,_)=>await Start();stop.Click+=(_,_)=>session?.Cancel();FormClosing+=(_,_)=>session?.Cancel();
    }
    async Task Start(){
        if(session!=null)return;
        if(!IPAddress.TryParse(address.Text.Trim(),out var ip)||ip.AddressFamily!=AddressFamily.InterNetwork){status.Text="Enter the TV IPv4 address.";return;}
        string token=code.Text.Trim().ToLowerInvariant();if(token.Length!=32||!token.All(Uri.IsHexDigit)){status.Text="Enter the one-time code shown on the TV.";return;}
        if(MessageBox.Show(this,"Share your entire primary screen"+(audio.Checked?" and system audio":"")+" with this TV?","AirBridge",MessageBoxButtons.OKCancel,MessageBoxIcon.Question)!=DialogResult.OK)return;
        var settings=new[]{(640,5),(960,10),(1280,12)}[quality.SelectedIndex];bool sound=audio.Checked;
        var cts=new CancellationTokenSource();session=cts;start.Enabled=false;stop.Enabled=true;address.Enabled=code.Enabled=quality.Enabled=audio.Enabled=false;code.Clear();status.Text="Connecting…";
        var progress=new Progress<string>(s=>{if(!IsDisposed&&session==cts)status.Text=s;});
        try{await Task.Run(()=>Sender.Run(ip,token,settings.Item1,settings.Item2,sound,progress,cts.Token));if(!IsDisposed)status.Text="Disconnected";}
        catch(OperationCanceledException){if(!IsDisposed)status.Text="Stopped";}catch(Exception ex){if(!IsDisposed)status.Text=cts.IsCancellationRequested?"Stopped":"Connection ended: "+ex.Message;}
        finally{session=null;cts.Dispose();if(!IsDisposed){start.Enabled=true;stop.Enabled=false;address.Enabled=code.Enabled=quality.Enabled=audio.Enabled=true;}}
    }
}
sealed class SecureWriter : IDisposable {
    readonly NetworkStream stream;readonly AesGcm cipher;long seq;
    SecureWriter(NetworkStream stream,byte[] key){this.stream=stream;cipher=new AesGcm(key,16);CryptographicOperations.ZeroMemory(key);}
    static byte[] Mac(byte[] key,string label,byte[] client,byte[] server){using var h=new HMACSHA256(key);return h.ComputeHash(Encoding.ASCII.GetBytes(label+"ABPC2").Concat(client).Concat(server).ToArray());}
    public static async Task<SecureWriter> Connect(NetworkStream s,string token,CancellationToken ct){
        byte[] key=Convert.FromHexString(token), client=RandomNumberGenerator.GetBytes(32),server=new byte[32],proof=new byte[32];
        try{await s.WriteAsync("ABPC2"u8.ToArray(),ct);await s.WriteAsync(client,ct);await s.ReadExactlyAsync(server,ct);await s.ReadExactlyAsync(proof,ct);
            if(!CryptographicOperations.FixedTimeEquals(proof,Mac(key,"server",client,server)))throw new IOException("Incorrect TV or code");
            await s.WriteAsync(Mac(key,"client",client,server),ct);await s.ReadExactlyAsync(proof,ct);
            if(!CryptographicOperations.FixedTimeEquals(proof,Mac(key,"ready",client,server)))throw new IOException("Receiver not ready");
            return new SecureWriter(s,Mac(key,"stream",client,server));
        }finally{CryptographicOperations.ZeroMemory(key);}
    }
    public async Task Write(byte type,byte[] data,CancellationToken ct){
        if(seq==long.MaxValue)throw new IOException("Session limit");
        byte[] packet=new byte[5+data.Length+16],nonce=new byte[12];packet[0]=type;BinaryPrimitives.WriteInt32BigEndian(packet.AsSpan(1,4),data.Length);BinaryPrimitives.WriteInt64BigEndian(nonce.AsSpan(4),seq++);
        cipher.Encrypt(nonce,data,packet.AsSpan(5,data.Length),packet.AsSpan(5+data.Length,16),packet.AsSpan(0,5));
        using var deadline=CancellationTokenSource.CreateLinkedTokenSource(ct);deadline.CancelAfter(5000);await stream.WriteAsync(packet,deadline.Token);
    }
    public void Dispose()=>cipher.Dispose();
}
static class Sender {
    static byte[]? ConvertAudio(byte[] data,int count,WaveFormat f){
        bool floating=f.Encoding==WaveFormatEncoding.IeeeFloat||(f is WaveFormatExtensible e&&e.SubFormat==new Guid("00000003-0000-0010-8000-00aa00389b71"));
        bool pcm=f.Encoding==WaveFormatEncoding.Pcm||(f is WaveFormatExtensible p&&p.SubFormat==new Guid("00000001-0000-0010-8000-00aa00389b71"));
        if(f.SampleRate is not (44100 or 48000)||f.Channels is <1 or >2||!(floating&&f.BitsPerSample==32||pcm&&f.BitsPerSample==16))return null;
        int bytes=f.BitsPerSample/8,samples=count/bytes;samples-=samples%f.Channels;if(samples<1||samples*2+5>32768)return null;
        byte[] result=new byte[samples*2+5];BinaryPrimitives.WriteInt32BigEndian(result,f.SampleRate);result[4]=(byte)f.Channels;
        if(!floating)Buffer.BlockCopy(data,0,result,5,samples*2);
        else for(int i=0;i<samples;i++){float v=BitConverter.ToSingle(data,i*4);if(!float.IsFinite(v))v=0;BinaryPrimitives.WriteInt16LittleEndian(result.AsSpan(5+i*2), (short)(Math.Clamp(v,-1,1)*32767));}
        return result;
    }
    public static async Task Run(IPAddress ip,string token,int width,int fps,bool sound,IProgress<string> progress,CancellationToken ct){
        using var tcp=new TcpClient(){NoDelay=true};using var cancel=ct.Register(()=>tcp.Dispose());
        using var deadline=CancellationTokenSource.CreateLinkedTokenSource(ct);deadline.CancelAfter(5000);await tcp.ConnectAsync(ip,47831,deadline.Token);using var stream=tcp.GetStream();using var writer=await SecureWriter.Connect(stream,token,deadline.Token);
        var queue=Channel.CreateBounded<byte[]>(new BoundedChannelOptions(4){FullMode=BoundedChannelFullMode.DropOldest,SingleReader=true});
        WasapiLoopbackCapture? capture=null;string audioStatus="video only";
        try{
            if(sound){try{capture=new WasapiLoopbackCapture();var f=capture.WaveFormat;if(ConvertAudio(new byte[f.BlockAlign],f.BlockAlign,f)==null)throw new NotSupportedException("Unsupported audio format; use stereo 44.1/48 kHz");
                capture.DataAvailable+=(_,e)=>{
                    int framesPerPacket=(32768-5)/(2*f.Channels);
                    int chunkBytes=framesPerPacket*f.BlockAlign;
                    int usable=e.BytesRecorded-e.BytesRecorded%f.BlockAlign;
                    for(int offset=0;offset<usable;offset+=chunkBytes){
                        int count=Math.Min(chunkBytes,usable-offset);
                        byte[] chunk=new byte[count];Buffer.BlockCopy(e.Buffer,offset,chunk,0,count);
                        var packet=ConvertAudio(chunk,count,f);if(packet!=null)queue.Writer.TryWrite(packet);
                    }
                };capture.StartRecording();audioStatus="video + audio";}
                catch(Exception){capture?.Dispose();capture=null;audioStatus="video only (audio unavailable)";}}
            var screen=Screen.PrimaryScreen??throw new IOException("No primary screen");var bounds=screen.Bounds;double ratio=Math.Min(1,Math.Min(width/(double)bounds.Width,720.0/bounds.Height));int w=Math.Max(1,(int)(bounds.Width*ratio)),h=Math.Max(1,(int)(bounds.Height*ratio));
            using var source=new Bitmap(bounds.Width,bounds.Height,PixelFormat.Format24bppRgb);using var scaled=new Bitmap(w,h,PixelFormat.Format24bppRgb);using var grab=Graphics.FromImage(source);using var resize=Graphics.FromImage(scaled);resize.InterpolationMode=InterpolationMode.Bilinear;
            var jpeg=ImageCodecInfo.GetImageEncoders().First(x=>x.MimeType=="image/jpeg");using var ep=new EncoderParameters(1);ep.Param[0]=new EncoderParameter(System.Drawing.Imaging.Encoder.Quality,65L);using var memory=new MemoryStream();
            progress.Report($"Sharing {w}×{h} · {fps} FPS · {audioStatus}");var timer=System.Diagnostics.Stopwatch.StartNew();long next=0;
            while(!ct.IsCancellationRequested){
                // Limit audio per cycle so video is never starved by audio callbacks.
                for(int i=0;i<4&&queue.Reader.TryRead(out var packet);i++)await writer.Write(2,packet,ct);
                long now=timer.ElapsedMilliseconds;
                if(now>=next){grab.CopyFromScreen(bounds.Location,Point.Empty,bounds.Size);resize.DrawImage(source,0,0,w,h);memory.SetLength(0);memory.Position=0;scaled.Save(memory,jpeg,ep);if(memory.Length<=524288)await writer.Write(1,memory.ToArray(),ct);next=now+1000/fps;}
                await Task.Delay(10,ct);
            }
        }finally{if(capture!=null){try{capture.StopRecording();}finally{capture.Dispose();}}}
    }
}
