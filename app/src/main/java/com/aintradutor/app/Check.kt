package com.aintradutor.app

/** Verificação das traduções: lista o que pode dar problema no jogo. */
object Check {
    const val LIMITE = 1
    const val NAO_CABE = 2
    const val MARCADOR = 3
    const val CHARS = 4
    const val INCOMPLETA = 5
    const val RASCUNHO = 6
    const val MARCADA = 7
    const val GLOSSARIO = 8

    val names = arrayOf(
        "Todos",
        "Passa do limite",
        "Não cabe nem reajustando",
        "Marcador faltando",
        "Caracteres que viram ?",
        "Fala incompleta",
        "Rascunho automático (revisar)",
        "Marcada para revisar",
        "Glossário"
    )

    class Problem(val idx: Int, val kind: Int, val info: String)

    fun scan(strip: Boolean): List<Problem> {
        val orig = Store.originals
        val trans = Store.trans
        val out = ArrayList<Problem>()
        val enc = AinFile.CP932.newEncoder()
        val isAin = Store.ain?.groupsLines == true

        for (i in trans.indices) {
            val t = trans[i] ?: continue
            val lim = Store.limitOf(i)
            if (lim > 0 && t.length > lim) out.add(Problem(i, LIMITE, "${t.length}/$lim caracteres"))

            val o = orig[i]
            if (isAin && o.isNotEmpty()) {
                val c = o[0]
                if ((c == ' ' || c == '`') && !t.startsWith(c)) {
                    out.add(Problem(i, MARCADOR, if (c == ' ') "falta espaço no começo" else "falta crase no começo"))
                }
                if (o.endsWith("\"") && !t.endsWith("\"")) out.add(Problem(i, MARCADOR, "falta aspas no fim"))
            }

            val shownText = if (!isAin) "" else if (strip) AinFile.stripAccents(t) else t
            val bad = LinkedHashSet<Char>()
            for (ch in shownText) if (!enc.canEncode(ch)) bad.add(ch)
            if (bad.isNotEmpty()) out.add(Problem(i, CHARS, "caracteres: ${bad.joinToString(" ")}"))
            if (i in Store.drafts.indices && Store.drafts[i]) out.add(Problem(i, RASCUNHO, "tradução automática, revise"))
        }

        for (u in Wrap.units(orig)) {
            var have = 0
            var firstMissing = -1
            var over = false
            for (i in u) {
                val t = trans[i]
                if (t != null) {
                    have++
                    if (t.length > Store.limitOf(i)) over = true
                } else if (firstMissing < 0) {
                    firstMissing = i
                }
            }
            if (have > 0 && have < u.size) {
                out.add(Problem(firstMissing, INCOMPLETA, "faltam ${u.size - have} de ${u.size} falas deste trecho"))
            } else if (have == u.size && over) {
                val r = Wrap.rewrap(u, orig, trans) { Store.limitOf(it) }
                if (r.lines == null && r.reason.startsWith("não cabe")) {
                    out.add(Problem(u[0], NAO_CABE, r.reason))
                }
            }
        }
        for (i in Store.flags.indices) {
            if (Store.flags[i]) out.add(Problem(i, MARCADA, "marcada por você"))
        }

        // glossário: o termo aparece no original do trecho, mas a tradução não usa a forma definida
        val terms = Store.glossary.filter { it.term.isNotBlank() && it.target.isNotBlank() }
        if (terms.isNotEmpty()) {
            val rxs = terms.map {
                Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(it.term) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
            }
            for (u in Store.units()) {
                var first = -1
                val so = StringBuilder()
                val st = StringBuilder()
                for (i in u) {
                    so.append(orig[i]).append(' ')
                    val t = trans[i]
                    if (t != null) {
                        if (first < 0) first = i
                        st.append(t).append(' ')
                    }
                }
                if (first < 0) continue
                for ((k, e) in terms.withIndex()) {
                    if (rxs[k].containsMatchIn(so) && !st.contains(e.target, ignoreCase = true)) {
                        out.add(Problem(first, GLOSSARIO, "\"${e.term}\" deveria virar \"${e.target}\""))
                    }
                }
            }
        }
        out.sortBy { it.idx }
        return out
    }
}
