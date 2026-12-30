import io.github.jqssun.airplay.miracast.MiracastPolicy
fun main() {
    var n=0
    listOf("Miracast", "Wi-Fi Display Sink", "Screen Mirroring", "Беспроводной дисплей", "Wireless Display").forEach { check(MiracastPolicy.candidate(it,"com.vendor.app","Main")); n++ }
    check(MiracastPolicy.candidate("Receiver","com.vendor.wfdsink","Main")); n++
    check(MiracastPolicy.candidate("Receiver","com.vendor.app","WifiDisplaySinkActivity")); n++
    listOf("Settings","YouTube","AirPlay","DLNA","Wi-Fi Direct").forEach { check(!MiracastPolicy.candidate(it,"com.vendor.app","Main")); n++ }
    for (i in 0..31) {
        val bits=(0..4).map { i and (1 shl it) != 0 }
        check(MiracastPolicy.eligible(bits[0],bits[1],bits[2],bits[3],bits[4])==(i==15)); n++
    }
    println("PASS: $n Miracast candidate/eligibility checks")
}
