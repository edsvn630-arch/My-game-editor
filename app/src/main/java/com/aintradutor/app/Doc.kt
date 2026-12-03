package com.aintradutor.app

/** Um arquivo de textos que o app sabe abrir e gravar (.ain, .json...). */
interface Doc {
    /** Tipo do arquivo: "ain" ou "json". */
    val kind: String

    /** true = as falas vêm em linhas de uma mesma frase (regras de aspas/crase/espaço do .ain). */
    val groupsLines: Boolean

    /** Os textos principais (falas). */
    fun texts(): Array<String>

    /** Textos do sistema (vazio se o formato não tiver). */
    fun sysTexts(): Array<String>

    fun describe(): String

    /** Monta o arquivo novo com as traduções (null/vazio mantém o original). */
    fun build(translations: Array<String?>, strip: Boolean, sys: Array<String?>?): ByteArray

    /** Pista de onde o texto fica no arquivo (ex.: o caminho no JSON). */
    fun hint(i: Int): String = ""
}

object Docs {
    private fun looksLikeJson(data: ByteArray): Boolean {
        var i = 0
        if (data.size >= 3 && data[0] == 0xEF.toByte() && data[1] == 0xBB.toByte() && data[2] == 0xBF.toByte()) i = 3
        while (i < data.size && (data[i] == ' '.code.toByte() || data[i] == '\n'.code.toByte() ||
                data[i] == '\r'.code.toByte() || data[i] == '\t'.code.toByte())
        ) i++
        return i < data.size && (data[i] == '{'.code.toByte() || data[i] == '['.code.toByte())
    }

    /** Escolhe o leitor certo pelo conteúdo e pelo nome do arquivo. */
    fun parse(data: ByteArray, name: String): Doc =
        if (name.endsWith(".json", ignoreCase = true) || looksLikeJson(data)) JsonFile.parse(data) else AinFile.parse(data)
}
