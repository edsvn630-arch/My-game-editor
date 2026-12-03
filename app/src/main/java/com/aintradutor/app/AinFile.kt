package com.aintradutor.app

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.text.Normalizer
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Arquivo .ain da AliceSoft. Formatos aceitos:
 *  - System 4 sem compressão (começa com VERS);
 *  - System 4 comprimido (AI2, zlib) — versões 5 em diante;
 *  - System 4 criptografado (versões 4 e anteriores, como Sengoku Rance);
 *  - System 3.9 (AINI, bytes girados) — só as mensagens (seção MSGI).
 * Mexe só nas tabelas de texto: falas (MSG0, MSG1 ou MSGI) e textos do sistema (STR0).
 * O resto do arquivo é copiado igual.
 */
class AinFile private constructor(
    private val raw: ByteArray,
    private val msg: Tbl,
    private val str: Tbl?,
    private val container: Int,
    val version: Int
) : Doc {

    /**
     * Tabela de textos: tagPos = posição da etiqueta; os textos vão de tagPos+dataOffset até end.
     * dataOffset é 8 (etiqueta + quantidade) ou 12 na MSG1, que tem um campo extra depois da quantidade.
     */
    class Tbl(
        val tag: String,
        val tagPos: Int,
        val end: Int,
        val list: List<ByteArray>,
        val obf: Boolean,
        val dataOffset: Int
    )

    val originals: List<ByteArray> get() = msg.list
    val strOriginals: List<ByteArray> get() = str?.list ?: emptyList()

    override val kind: String = "ain"
    override val groupsLines: Boolean = true
    override fun texts(): Array<String> = Array(msg.list.size) { String(msg.list[it], CP932) }
    override fun sysTexts(): Array<String> = Array(strOriginals.size) { String(strOriginals[it], CP932) }

    override fun describe(): String {
        val kind = when (container) {
            C_AI2 -> "comprimido (AI2)"
            C_MT -> "criptografado (System 4 antigo)"
            C_ROT -> "System 3.9"
            else -> "sem compressão"
        }
        return "AIN versão $version • $kind • ${msg.list.size} entradas de fala (${msg.tag})" +
            (if (str != null) " • ${str.list.size} textos do sistema (STR0)" else "")
    }

    private fun encodeTable(t: Tbl, tr: Array<String?>?, strip: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        for (i in t.list.indices) {
            val s = tr?.getOrNull(i)
            val bytes = if (s.isNullOrEmpty()) t.list[i] else encode(s, strip)
            if (t.obf) {
                // MSG1: tamanho (4 bytes) + texto "embaralhado" (soma 0x60 + posição)
                val n = bytes.size
                out.write(n and 0xff)
                out.write((n shr 8) and 0xff)
                out.write((n shr 16) and 0xff)
                out.write((n shr 24) and 0xff)
                for (k in bytes.indices) out.write((bytes[k].toInt() + 0x60 + k) and 0xff)
            } else {
                out.write(bytes)
                out.write(0)
            }
        }
        return out.toByteArray()
    }

    /**
     * Monta um .ain novo. translations[i] == null/vazio mantém a fala original.
     * sys = traduções dos textos do sistema (STR0), se houver.
     */
    override fun build(translations: Array<String?>, strip: Boolean, sys: Array<String?>?): ByteArray {
        val parts = ArrayList<Triple<Int, Int, ByteArray>>()
        parts.add(Triple(msg.tagPos + msg.dataOffset, msg.end, encodeTable(msg, translations, strip)))
        if (str != null) parts.add(Triple(str.tagPos + str.dataOffset, str.end, encodeTable(str, sys, strip)))
        parts.sortBy { it.first }

        val out = ByteArrayOutputStream(raw.size + 1_000_000)
        var pos = 0
        for ((s, e, b) in parts) {
            out.write(raw, pos, s - pos)
            out.write(b)
            pos = e
        }
        out.write(raw, pos, raw.size - pos)
        val body = out.toByteArray()

        return when (container) {
            C_MT -> Ciphers.mtXor(body)
            C_ROT -> Ciphers.rotEncrypt(body)
            C_AI2 -> {
                val def = Deflater(9)
                def.setInput(body)
                def.finish()
                val comp = ByteArrayOutputStream(body.size / 3 + 1024)
                val buf = ByteArray(65536)
                while (!def.finished()) {
                    val n = def.deflate(buf)
                    comp.write(buf, 0, n)
                }
                def.end()
                val c = comp.toByteArray()
                val header = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
                header.put(byteArrayOf(0x41, 0x49, 0x32, 0))
                header.putInt(0)
                header.putInt(body.size)
                header.putInt(c.size)
                header.array() + c
            }
            else -> body
        }
    }

    companion object {
        val CP932: Charset = Charset.forName("windows-31j")

        private const val C_RAW = 0
        private const val C_AI2 = 1
        private const val C_MT = 2
        private const val C_ROT = 3

        private fun looksLikeTag(raw: ByteArray, q: Int): Boolean {
            if (q + 4 > raw.size) return false
            for (k in 0 until 4) {
                val c = raw[q + k].toInt()
                if (!((c in 'A'.code..'Z'.code) || (c in '0'.code..'9'.code))) return false
            }
            return true
        }

        private fun int32(raw: ByteArray, p: Int): Int =
            (raw[p].toInt() and 0xff) or ((raw[p + 1].toInt() and 0xff) shl 8) or
                ((raw[p + 2].toInt() and 0xff) shl 16) or ((raw[p + 3].toInt() and 0xff) shl 24)

        /** Tabela de textos terminados em zero (MSG0, STR0, MSGI): tag + quantidade + textos. */
        private fun readNull(raw: ByteArray, tag: String, accept: (ByteArray, Int) -> Boolean): Tbl? {
            var p = indexOf(raw, tag, 0)
            while (p >= 0) {
                if (p + 8 <= raw.size) {
                    val n = int32(raw, p + 4)
                    if (n in 1..2_000_000) {
                        val list = ArrayList<ByteArray>(n)
                        var q = p + 8
                        var ok = true
                        for (k in 0 until n) {
                            var e = q
                            while (e < raw.size && raw[e] != 0.toByte()) e++
                            if (e >= raw.size) {
                                ok = false
                                break
                            }
                            list.add(raw.copyOfRange(q, e))
                            q = e + 1
                        }
                        if (ok && accept(raw, q)) return Tbl(tag, p, q, list, false, 8)
                    }
                }
                p = indexOf(raw, tag, p + 1)
            }
            return null
        }

        /**
         * MSG1 (jogos novos): "MSG1", quantidade, um campo extra de 4 bytes e, para cada fala,
         * tamanho + texto embaralhado (cada byte somado a 0x60 e à sua posição).
         */
        private fun readMsg1(raw: ByteArray): Tbl? {
            var p = indexOf(raw, "MSG1", 0)
            while (p >= 0) {
                if (p + 12 <= raw.size) {
                    val n = int32(raw, p + 4)
                    if (n in 1..2_000_000) {
                        val list = ArrayList<ByteArray>(n)
                        var q = p + 12
                        var ok = true
                        for (k in 0 until n) {
                            if (q + 4 > raw.size) {
                                ok = false
                                break
                            }
                            val len = int32(raw, q)
                            if (len < 0 || q + 4 + len > raw.size) {
                                ok = false
                                break
                            }
                            val s = ByteArray(len)
                            for (j in 0 until len) {
                                s[j] = (((raw[q + 4 + j].toInt() and 0xff) - j - 0x60) and 0xff).toByte()
                            }
                            list.add(s)
                            q += 4 + len
                        }
                        if (ok && looksLikeTag(raw, q)) return Tbl("MSG1", p, q, list, true, 12)
                    }
                }
                p = indexOf(raw, "MSG1", p + 1)
            }
            return null
        }

        private fun hex(data: ByteArray): String =
            data.take(4).joinToString(" ") { String.format("%02x", it.toInt() and 0xff) }

        fun parse(data: ByteArray): AinFile {
            val raw: ByteArray
            val container: Int
            val head = if (data.size >= 4) String(data, 0, 4, Charsets.ISO_8859_1) else ""
            if (data.size > 16 && head.startsWith("AI2")) {
                val usize = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).getInt(8)
                val buf = ByteArray(usize)
                val inf = Inflater()
                inf.setInput(data, 16, data.size - 16)
                var off = 0
                while (off < usize) {
                    val n = inf.inflate(buf, off, usize - off)
                    if (n == 0 && (inf.finished() || inf.needsInput())) break
                    off += n
                }
                inf.end()
                require(off == usize) { "Falha ao descomprimir o .ain" }
                raw = buf
                container = C_AI2
            } else if (head == "VERS") {
                raw = data
                container = C_RAW
            } else if (head == "AINI") {
                raw = Ciphers.rotDecrypt(data)
                container = C_ROT
            } else if (data.size > 16 && String(Ciphers.mtXor(data.copyOf(8)), 0, 4, Charsets.ISO_8859_1) == "VERS") {
                raw = Ciphers.mtXor(data)
                container = C_MT
            } else {
                throw IllegalArgumentException(
                    "Formato de .ain não reconhecido (primeiros bytes: ${hex(data)}). " +
                        "O app lê System 4 (comprimido, sem compressão e criptografado) e System 3.9."
                )
            }

            val version = if (raw.size >= 8 && String(raw, 0, 4, Charsets.ISO_8859_1) == "VERS") int32(raw, 4) else -1

            // tabela das falas: MSG0, depois MSG1 (jogos novos), depois MSGI (System 3.9)
            var msg = readNull(raw, "MSG0") { r, q -> looksLikeTag(r, q) }
            if (msg == null) msg = readMsg1(raw)
            if (msg == null && container == C_ROT) {
                msg = readNull(raw, "MSGI") { r, q -> q == r.size || looksLikeTag(r, q) }
            }
            if (msg == null) {
                throw IllegalArgumentException(
                    "Não achei as falas neste .ain (versão $version). Procurei as seções MSG0, MSG1 e MSGI. " +
                        "Me mande o arquivo para eu adicionar o suporte."
                )
            }

            // textos do sistema (opcional, só System 4)
            var str: Tbl? = null
            if (container != C_ROT) {
                val s = readNull(raw, "STR0") { r, q -> q == r.size || looksLikeTag(r, q) }
                if (s != null && (s.tagPos >= msg.end || s.end <= msg.tagPos)) str = s
            }
            return AinFile(raw, msg, str, container, version)
        }

        private fun indexOf(a: ByteArray, s: String, from: Int): Int {
            val t = s.toByteArray(Charsets.ISO_8859_1)
            var i = from
            while (i <= a.size - t.size) {
                var j = 0
                while (j < t.size && a[i + j] == t[j]) j++
                if (j == t.size) return i
                i++
            }
            return -1
        }

        /** O jogo não mostra acentos nem "ç": tira os acentos das letras latinas. */
        fun stripAccents(s: String): String {
            val sb = StringBuilder(s.length)
            for (c in s) {
                if (c.code in 0xC0..0x17F) {
                    val d = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
                    sb.append(d[0])
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }

        fun encode(s: String, strip: Boolean = true): ByteArray =
            (if (strip) stripAccents(s) else s).toByteArray(CP932)
    }
}
