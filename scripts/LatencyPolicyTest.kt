import io.github.jqssun.airplay.renderer.*
fun main() {
    var tests = 0
    fun verify(ok: Boolean) { check(ok) { "case ${tests+1}" }; tests++ }
    val manual = AudioConfig(cushionMs=70, percentilePct=90, oboeBufferFrames=512, forceSwAlac=true, benchmarkLog=true)
    verify(LatencyPolicy.audio("custom", manual)==manual)
    verify(LatencyPolicy.audio("unknown", manual)==manual)
    for ((mode,pct) in listOf("fast" to 85,"balanced" to 95,"stable" to 99)) {
        val c=LatencyPolicy.audio(mode,manual)
        verify(c.cushionMs==0 && c.oboeBufferFrames==0 && c.percentilePct==pct)
        verify(c.forceSwAlac && c.benchmarkLog && c.lowLatency==(mode!="stable"))
        verify(LatencyPolicy.scheduled(mode,false)==(mode!="fast"))
    }
    verify(LatencyPolicy.scheduled("custom",true)); verify(!LatencyPolicy.scheduled("custom",false))
    val p=FramePacer(); val t=1_000_000_000L
    verify(p.releaseAt(0,t,40)==t)
    verify(p.releaseAt(16_000,t+10_000_000,40)==t+16_000_000)
    verify(p.releaseAt(20_000,t+25_000_000,40)==t+25_000_000)
    verify(p.releaseAt(1_000_000,t+30_000_000,40)==t+30_000_000 && p.resets==1L)
    verify(p.releaseAt(0,t+40_000_000,40)==t+40_000_000 && p.resets==2L)
    p.reset(); verify(p.resets==0L)
    verify(p.releaseAt(Long.MIN_VALUE,t,40)==t)
    verify(p.releaseAt(Long.MAX_VALUE,t+1,40)==t+1 && p.resets==1L)
    val random=kotlin.random.Random(42)
    for (lead in listOf(0L,40L,80L,1000L,-10L)) {
        p.reset()
        repeat(2000) { i ->
            val now=t+i*16_000_000L
            val out=p.releaseAt(random.nextLong(),now,lead)
            verify(out>=now && out-now<=lead.coerceIn(0,100)*1_000_000)
        }
    }
    p.reset(); verify(p.releaseAt(0,Long.MAX_VALUE-5,40)==Long.MAX_VALUE-5)
    verify(p.releaseAt(10,Long.MAX_VALUE-4,40)==Long.MAX_VALUE-4)
    println("PASS: $tests latency policy checks")
}
