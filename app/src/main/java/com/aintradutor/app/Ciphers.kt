package com.aintradutor.app

/** Cifras usadas pelos arquivos .ain da AliceSoft. */
object Ciphers {
    private const val N = 624
    private const val M = 397
    private const val UPPER = Int.MIN_VALUE // 0x80000000
    private const val LOWER = 0x7fffffff
    private val MATRIX_A = 0x9908b0df.toInt()
    private val MASK_B = 0x9d2c5680.toInt()
    private val MASK_C = 0xefc60000.toInt()

    /**
     * System 4 criptografado (jogos mais antigos, como Sengoku Rance): cada byte do arquivo é
     * combinado (XOR) com o byte baixo da saída de um Mersenne Twister antigo (mt19937int.c,
     * inicialização com 69069) de semente 0x5D3E3. A mesma função cifra e decifra.
     */
    fun mtXor(data: ByteArray, seed: Int = 0x5D3E3): ByteArray {
        val mt = IntArray(N)
        mt[0] = seed
        for (i in 1 until N) mt[i] = 69069 * mt[i - 1]
        var idx = N
        val out = ByteArray(data.size)
        for (p in data.indices) {
            if (idx >= N) {
                for (kk in 0 until N - M) {
                    val y = (mt[kk] and UPPER) or (mt[kk + 1] and LOWER)
                    mt[kk] = mt[kk + M] xor (y ushr 1) xor (if ((y and 1) != 0) MATRIX_A else 0)
                }
                for (kk in N - M until N - 1) {
                    val y = (mt[kk] and UPPER) or (mt[kk + 1] and LOWER)
                    mt[kk] = mt[kk + (M - N)] xor (y ushr 1) xor (if ((y and 1) != 0) MATRIX_A else 0)
                }
                val y = (mt[N - 1] and UPPER) or (mt[0] and LOWER)
                mt[N - 1] = mt[M - 1] xor (y ushr 1) xor (if ((y and 1) != 0) MATRIX_A else 0)
                idx = 0
            }
            var y = mt[idx++]
            y = y xor (y ushr 11)
            y = y xor ((y shl 7) and MASK_B)
            y = y xor ((y shl 15) and MASK_C)
            y = y xor (y ushr 18)
            out[p] = (data[p].toInt() xor (y and 0xff)).toByte()
        }
        return out
    }

    /** System 3.9 (AINI): tudo depois dos 4 primeiros bytes é girado 2 bits. Decifra. */
    fun rotDecrypt(data: ByteArray): ByteArray {
        val out = data.copyOf()
        for (i in 4 until out.size) {
            val v = out[i].toInt() and 0xff
            out[i] = (((v shr 6) or (v shl 2)) and 0xff).toByte()
        }
        return out
    }

    /** System 3.9: faz o giro contrário (cifra). */
    fun rotEncrypt(data: ByteArray): ByteArray {
        val out = data.copyOf()
        for (i in 4 until out.size) {
            val v = out[i].toInt() and 0xff
            out[i] = (((v shr 2) or (v shl 6)) and 0xff).toByte()
        }
        return out
    }
}
