package id.pengawas.sekolah.data

/** Memecah naskah SQL menjadi pernyataan. Titik koma di dalam teks tidak memecah. */
fun splitSql(script: String): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var inText = false
    var i = 0
    while (i < script.length) {
        val c = script[i]
        if (!inText && c == '-' && script.getOrNull(i + 1) == '-') {
            while (i < script.length && script[i] != '\n') i++
            continue
        }
        if (c == '\'') inText = !inText
        if (c == ';' && !inText) {
            result.add(current.toString().trim())
            current.clear()
        } else {
            current.append(c)
        }
        i++
    }
    result.add(current.toString().trim())
    return result.filter { it.isNotEmpty() }
}
