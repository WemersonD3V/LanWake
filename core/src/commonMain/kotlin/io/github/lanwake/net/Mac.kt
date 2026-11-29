package io.github.lanwake.net

object Mac {
    private val separators = Regex("[:\\-. ]")
    private val hex12 = Regex("[0-9A-Fa-f]{12}")

    /** Aceita 00:11:22:33:44:55, 00-11-..., 0011.2233.4455 ou 001122334455. */
    fun parse(text: String): ByteArray? {
        val hex = text.trim().replace(separators, "")
        if (!hex.matches(hex12)) return null
        return ByteArray(6) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    fun format(text: String): String? =
        parse(text)?.joinToString(":") { (it.toInt() and 0xFF).toString(16).padStart(2, '0').uppercase() }
}

object WolPacket {
    /** 6 bytes 0xFF + 16 repetições do MAC (+ senha SecureOn opcional de 6 bytes). */
    fun magicPacket(mac: ByteArray, secureOn: ByteArray? = null): ByteArray {
        require(mac.size == 6) { "MAC deve ter 6 bytes" }
        val p = ByteArray(6 + 16 * 6 + (secureOn?.size ?: 0))
        for (i in 0 until 6) p[i] = 0xFF.toByte()
        for (i in 0 until 16) mac.copyInto(p, 6 + i * 6)
        secureOn?.copyInto(p, 6 + 16 * 6)
        return p
    }
}
