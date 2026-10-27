package com.example.smsclone.domain

/**
 * S15 Attach contact. The clone sends no MMS, so a contact travels as vCard 3.0 text in the body of an ordinary SMS.
 * Kept short on purpose (name and numbers only): every extra line is another SMS part.
 */
object VCard {
    fun build(name: String, numbers: List<String>): String {
        val n = name.trim().ifEmpty { numbers.firstOrNull().orEmpty() }
        val lines = buildList {
            add("BEGIN:VCARD")
            add("VERSION:3.0")
            add("FN:${escape(n)}")
            numbers.map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { add("TEL;TYPE=CELL:$it") }
            add("END:VCARD")
        }
        return lines.joinToString("\n")
    }

    /** RFC 6350 3.4: backslash, comma and semicolon are escaped in text values. */
    private fun escape(v: String) = v.replace("\\", "\\\\").replace(",", "\\,").replace(";", "\\;").replace("\n", " ")
}
