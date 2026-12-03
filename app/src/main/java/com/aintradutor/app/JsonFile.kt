package com.aintradutor.app

/**
 * Arquivo JSON: cada valor de texto (não as chaves) vira uma fala editável. Ao salvar, só os
 * textos traduzidos são trocados dentro do arquivo original: formatação, números e o resto
 * da estrutura ficam exatamente como estavam.
 */
class JsonFile private constructor(
    private val text: String,
    private val bom: Boolean,
    private val spans: IntArray, // pares início/fim de cada texto (incluindo as aspas)
    private val values: Array<String>,
    private val paths: Array<String>
) : Doc {

    override val kind: String = "json"
    override val groupsLines: Boolean = false

    override fun texts(): Array<String> = values.copyOf()
    override fun sysTexts(): Array<String> = emptyArray()
    override fun hint(i: Int): String = paths.getOrNull(i) ?: ""
    override fun describe(): String = "JSON • ${values.size} textos (valores de texto)"

    override fun build(translations: Array<String?>, strip: Boolean, sys: Array<String?>?): ByteArray {
        val sb = StringBuilder(text.length + 1024)
        var pos = 0
        for (i in values.indices) {
            val t = translations.getOrNull(i)
            if (t.isNullOrEmpty()) continue
            sb.append(text, pos, spans[2 * i])
            sb.append('"').append(escape(t)).append('"')
            pos = spans[2 * i + 1]
        }
        sb.append(text, pos, text.length)
        val body = sb.toString().toByteArray(Charsets.UTF_8)
        return if (bom) byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + body else body
    }

    private class Frame(val obj: Boolean) {
        var idx = 0
        var key = ""
        var expectKey = true
    }

    companion object {
        private fun escape(t: String): String {
            val sb = StringBuilder(t.length + 8)
            for (c in t) {
                when (c) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    '\b' -> sb.append("\\b")
                    '\u000c' -> sb.append("\\f")
                    else -> if (c < ' ') sb.append(String.format("\\u%04x", c.code)) else sb.append(c)
                }
            }
            return sb.toString()
        }

        fun parse(data: ByteArray): JsonFile {
            var bom = false
            var s = String(data, Charsets.UTF_8)
            if (s.startsWith("\uFEFF")) {
                bom = true
                s = s.substring(1)
            }
            val first = s.firstOrNull { !it.isWhitespace() }
            require(first == '{' || first == '[') { "Este arquivo não parece ser um JSON (deveria começar com { ou [)." }

            val n = s.length
            var i = 0
            val stack = ArrayList<Frame>()
            val spanList = ArrayList<Int>()
            val vals = ArrayList<String>()
            val pathList = ArrayList<String>()

            fun path(): String {
                val sb = StringBuilder()
                for (f in stack) {
                    if (f.obj) {
                        if (sb.isNotEmpty()) sb.append('.')
                        sb.append(f.key)
                    } else {
                        sb.append('[').append(f.idx).append(']')
                    }
                }
                return sb.toString()
            }

            while (i < n) {
                val c = s[i]
                if (c == '"') {
                    val start = i
                    i++
                    val sb = StringBuilder()
                    while (i < n && s[i] != '"') {
                        if (s[i] == '\\' && i + 1 < n) {
                            when (val e = s[i + 1]) {
                                'n' -> sb.append('\n')
                                'r' -> sb.append('\r')
                                't' -> sb.append('\t')
                                'b' -> sb.append('\b')
                                'f' -> sb.append('\u000c')
                                'u' -> {
                                    val code = if (i + 5 < n) s.substring(i + 2, i + 6).toIntOrNull(16) else null
                                    if (code != null) {
                                        sb.append(code.toChar())
                                        i += 4
                                    } else {
                                        sb.append('u')
                                    }
                                }
                                else -> sb.append(e)
                            }
                            i += 2
                        } else {
                            sb.append(s[i])
                            i++
                        }
                    }
                    val end = minOf(i + 1, n)
                    i = end
                    val top = stack.lastOrNull()
                    if (top != null && top.obj && top.expectKey) {
                        top.key = sb.toString()
                    } else {
                        spanList.add(start)
                        spanList.add(end)
                        vals.add(sb.toString())
                        pathList.add(path())
                    }
                } else if (c == '{') {
                    stack.add(Frame(true))
                    i++
                } else if (c == '[') {
                    stack.add(Frame(false))
                    i++
                } else if (c == '}' || c == ']') {
                    if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
                    i++
                } else if (c == ':') {
                    stack.lastOrNull()?.expectKey = false
                    i++
                } else if (c == ',') {
                    val t = stack.lastOrNull()
                    if (t != null) {
                        if (t.obj) t.expectKey = true else t.idx++
                    }
                    i++
                } else {
                    i++
                }
            }
            return JsonFile(s, bom, spanList.toIntArray(), vals.toTypedArray(), pathList.toTypedArray())
        }
    }
}
