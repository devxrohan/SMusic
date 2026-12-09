package com.devxrohan.smusic.utils

internal object DiagnosticLogRedactor {
    private val credentials = Regex(
        """(?i)\b(?:authorization|proxy-authorization|cookie|set-cookie|sapisid(?:hash)?|sp_dc|bearer|(?:access|refresh|id|auth|session)[_-]?token|token|(?:api|client|private|secret)[_-]?key|password|client[_-]?secret|session[_-]?id)\b""",
    )
    private val locations = Regex("""(?i)\b(?:https?|content|file|smusic|ftp):[^\s"'<>]+|/(?:data|storage|sdcard|mnt|system)/[^\s"'<>]+""")
    private val email = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val ipv4 = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")
    private val opaque = Regex("""(?<![\w@])[A-Za-z0-9_+/-]{32,}={0,2}(?![\w@])""")

    fun redact(line: String): String {
        if (credentials.containsMatchIn(line)) return "[Sensitive log entry hidden]"
        return opaque.replace(ipv4.replace(email.replace(locations.replace(line, "[location hidden]"),
            "[email hidden]"), "[IP hidden]"), "[identifier hidden]")
    }
}
