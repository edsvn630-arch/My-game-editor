package com.aintradutor.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * Glossário do projeto: termos (nomes, golpes, itens) que a tradução automática deve sempre
 * traduzir do mesmo jeito. Também dá para conferir onde a tradução não seguiu o glossário.
 */
class GlossaryActivity : AppCompatActivity() {

    private lateinit var adapter: Adapter
    private lateinit var info: TextView
    private var counts: IntArray = IntArray(0)

    private fun dp(v: Int) = Ui.dp(this, v)
    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_LONG).show()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Glossário"
        adapter = Adapter()

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL

        val card = Ui.card(this)
        card.addView(Ui.heading(this, "Termos do jogo"))
        card.addView(
            Ui.secondary(
                this,
                "Cadastre nomes, golpes e itens uma vez: a tradução automática passa a usar sempre a sua forma, " +
                    "mesmo que o Google traduza diferente. O glossário vale só para este jogo e entra no backup."
            ),
            Ui.lp(this, Ui.WRAP, Ui.WRAP, 0, 4, 0, 0)
        )
        root.addView(card, Ui.lp(this, Ui.MATCH, Ui.WRAP, 12, 10, 12, 6))

        val row = LinearLayout(this)
        row.addView(Ui.button(this, "Adicionar termo", true) { edit(-1) }, Ui.lp(this, 0, Ui.WRAP, 0, 0, 6, 0, 1f))
        row.addView(
            Ui.button(this, "Conferir uso no jogo", false) {
                val i = Intent(this, ProblemsActivity::class.java)
                i.putExtra("filter", Check.GLOSSARIO)
                startActivity(i)
            },
            Ui.lp(this, 0, Ui.WRAP, 0, 0, 0, 0, 1f)
        )
        root.addView(row, Ui.lp(this, Ui.MATCH, Ui.WRAP, 12, 0, 12, 6))

        info = Ui.secondary(this, "")
        info.setPadding(dp(16), dp(2), dp(16), dp(4))
        root.addView(info)

        val rv = RecyclerView(this)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter
        rv.clipToPadding = false
        rv.setPadding(0, dp(2), 0, dp(24))
        root.addView(rv, Ui.lp(this, Ui.MATCH, 0, 0, 0, 0, 0, 1f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        Store.loadPrefs(applicationContext)
        Store.restore(applicationContext)
        refresh()
    }

    private fun refresh() {
        if (Store.ain == null) {
            info.text = "Abra um .ain no app primeiro"
            adapter.notifyDataSetChanged()
            return
        }
        info.text = "${Store.glossary.size} termos neste jogo"
        counts = IntArray(Store.glossary.size) { -1 }
        adapter.notifyDataSetChanged()
        // conta em quantas falas cada termo aparece (em segundo plano)
        val terms = Store.glossary.map { it.term }
        val orig = Store.originals
        Thread {
            val res = IntArray(terms.size)
            for ((k, t) in terms.withIndex()) {
                if (t.isBlank()) continue
                val rx = Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(t) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
                var n = 0
                for (s in orig) if (s.isNotEmpty() && rx.containsMatchIn(s)) n++
                res[k] = n
            }
            runOnUiThread {
                if (res.size == Store.glossary.size) {
                    counts = res
                    adapter.notifyDataSetChanged()
                }
            }
        }.start()
    }

    private fun edit(index: Int) {
        if (Store.ain == null) {
            toast("Abra um .ain primeiro")
            return
        }
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), 0)
        val etTerm = EditText(this)
        etTerm.hint = "Termo no texto original (ex.: Fire Ball)"
        val etTarget = EditText(this)
        etTarget.hint = "Como deve ficar na tradução (ex.: Bola de Fogo)"
        if (index >= 0) {
            etTerm.setText(Store.glossary[index].term)
            etTarget.setText(Store.glossary[index].target)
        }
        box.addView(etTerm)
        box.addView(etTarget)
        val b = AlertDialog.Builder(this)
            .setTitle(if (index >= 0) "Editar termo" else "Novo termo")
            .setView(box)
            .setPositiveButton("Salvar") { _, _ ->
                val term = etTerm.text.toString().trim()
                val target = etTarget.text.toString().trim()
                if (term.isEmpty() || target.isEmpty()) {
                    toast("Preencha o termo e a tradução")
                } else {
                    if (index >= 0) {
                        Store.glossary[index].term = term
                        Store.glossary[index].target = target
                    } else {
                        Store.glossary.add(Gloss(term, target))
                    }
                    Store.persistAsync(applicationContext)
                    refresh()
                }
            }
            .setNegativeButton("Cancelar", null)
        if (index >= 0) {
            b.setNeutralButton("Apagar") { _, _ ->
                Store.glossary.removeAt(index)
                Store.persistAsync(applicationContext)
                refresh()
            }
        }
        b.show()
    }

    private class VH(v: View, val a: TextView, val b: TextView) : RecyclerView.ViewHolder(v)

    private inner class Adapter : RecyclerView.Adapter<VH>() {
        override fun getItemCount() = Store.glossary.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val ctx = parent.context
            val card = Ui.card(ctx)
            Ui.ripple(card)
            val lp = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(12), dp(4), dp(12), dp(4))
            card.layoutParams = lp
            val a = TextView(ctx)
            a.textSize = 16f
            a.setTextColor(Ui.color(ctx, R.color.text))
            val b = Ui.secondary(ctx, "")
            card.addView(a)
            card.addView(b, Ui.lp(ctx, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 4, 0, 0))
            return VH(card, a, b)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val g = Store.glossary[position]
            holder.a.text = "${g.term}  →  ${g.target}"
            val n = counts.getOrNull(position) ?: -1
            holder.b.text = if (n < 0) "contando..." else "aparece em $n falas do original"
            holder.itemView.setOnClickListener { edit(position) }
        }
    }
}
