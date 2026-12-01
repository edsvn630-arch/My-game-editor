package com.aintradutor.app

import android.content.Context

/**
 * Tarefa de tradução automática. Fica na memória do app (não na tela), então continua
 * rodando e o progresso continua disponível mesmo se você sair da tela e voltar.
 */
object AutoJob {
    @Volatile var running = false
    @Volatile var stop = false
    @Volatile var done = 0
    @Volatile var total = 0
    @Volatile var message = ""

    fun summary(): String {
        if (running) {
            return when {
                stop -> "Parando... ($done de $total)"
                total == 0 -> message
                else -> "Traduzindo... $done / $total"
            }
        }
        return message
    }

    /** Começa a traduzir os trechos sem tradução a partir da fala [from], até [count] trechos. */
    fun start(ctx: Context, from: Int, count: Int): Boolean {
        if (running) return false
        val app = ctx.applicationContext
        val pid = Store.projectId
        running = true
        stop = false
        done = 0
        total = 0
        message = "Conectando ao Google Tradutor..."
        Thread {
            try {
                Auto.ensureReady()
                val todo = ArrayList<IntArray>()
                for (u in Store.units()) {
                    if (u[0] < from) continue
                    if (u.all { Store.trans[it] == null }) {
                        todo.add(u)
                        if (todo.size >= count) break
                    }
                }
                total = todo.size
                var changed = false
                for (u in todo) {
                    if (stop) break
                    if (Store.projectId != pid) {
                        changed = true
                        break
                    }
                    Auto.translateUnit(u)
                    done++
                    if (done % 50 == 0) Store.persist(app)
                }
                Store.persist(app)
                message = when {
                    changed -> "Parado: o projeto foi trocado ($done de $total trechos traduzidos)."
                    stop -> "Parado: $done de $total trechos traduzidos como rascunho."
                    else -> "Pronto: $done trechos traduzidos como rascunho. " +
                        "Revise em Problemas e reajuste > Rascunho automático."
                }
            } catch (e: Throwable) {
                message = "Erro: ${e.message}. Confira a conexão com a internet e tente de novo."
                try {
                    Store.persist(app)
                } catch (e2: Throwable) {
                }
            } finally {
                running = false
            }
        }.start()
        return true
    }
}
