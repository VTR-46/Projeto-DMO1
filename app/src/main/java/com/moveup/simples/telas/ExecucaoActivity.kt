package com.moveup.simples.telas

import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.moveup.simples.R
import com.moveup.simples.dados.BancoDados
import com.moveup.simples.dados.CatalogoExercicios
import com.moveup.simples.databinding.ActivityExecucaoBinding
import com.moveup.simples.modelo.Exercicio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class ExecucaoActivity : AppCompatActivity() {
    private lateinit var vinculacao: ActivityExecucaoBinding
    private var exercicio: Exercicio? = null
    private var seriesConcluidas = 0
    private var tempoAcumulado = 0L
    private var serieIniciada = false
    private var executando = false

    override fun onCreate(estadoSalvo: Bundle?) {
        super.onCreate(estadoSalvo)
        enableEdgeToEdge()
        vinculacao = ActivityExecucaoBinding.inflate(layoutInflater)
        setContentView(vinculacao.root)
        RecursosTela.ajustarMargens(vinculacao.root)
        seriesConcluidas = estadoSalvo?.getInt("series_concluidas") ?: 0
        tempoAcumulado = estadoSalvo?.getLong("tempo_acumulado") ?: 0L
        serieIniciada = estadoSalvo?.getBoolean("serie_iniciada") ?: false
        vinculacao.cronometro.base = SystemClock.elapsedRealtime() - tempoAcumulado
        vinculacao.barraTitulo.setNavigationOnClickListener { finish() }
        vinculacao.btnIniciar.setOnClickListener { iniciarSerie() }
        vinculacao.btnConcluir.setOnClickListener { concluirSerie() }
        vinculacao.btnVoltar.setOnClickListener { finish() }
        carregarExercicio()
    }

    private fun carregarExercicio() {
        vinculacao.rolagem.isVisible = false
        lifecycleScope.launch {
            try {
                val id = intent.getLongExtra(DetalhesActivity.CHAVE_ID, 0)
                val selecionado = BancoDados.obterInstancia(this@ExecucaoActivity)
                    .exercicioDao().buscarPorId(id)
                if (selecionado == null) {
                    mostrarErro(R.string.exercicio_nao_encontrado)
                    return@launch
                }
                exercicio = selecionado
                vinculacao.tvNome.text = CatalogoExercicios.obterNome(this@ExecucaoActivity, selecionado)
                vinculacao.tvRepeticoes.text = getString(R.string.repeticoes_por_serie, selecionado.repeticoes)
                RecursosTela.mostrarImagem(vinculacao.imgExercicio, selecionado.imagemUri)
                atualizarControles()
                vinculacao.rolagem.isVisible = true
            } catch (erro: Exception) {
                if (erro is CancellationException) throw erro
                mostrarErro(R.string.erro_carregar)
            }
        }
    }

    private fun iniciarSerie() {
        val selecionado = exercicio ?: return
        if (executando || seriesConcluidas >= selecionado.series) return
        if (!serieIniciada) tempoAcumulado = 0L
        serieIniciada = true
        executando = true
        vinculacao.cronometro.base = SystemClock.elapsedRealtime() - tempoAcumulado
        vinculacao.cronometro.start()
        atualizarControles()
    }

    private fun pausarSerie() {
        if (!executando) return
        tempoAcumulado = SystemClock.elapsedRealtime() - vinculacao.cronometro.base
        vinculacao.cronometro.stop()
        executando = false
        atualizarControles()
    }

    private fun concluirSerie() {
        val selecionado = exercicio ?: return
        if (!executando || seriesConcluidas >= selecionado.series) return
        pausarSerie()
        seriesConcluidas++
        serieIniciada = false
        atualizarControles()
    }

    private fun atualizarControles() {
        val selecionado = exercicio ?: return
        val concluido = seriesConcluidas >= selecionado.series
        vinculacao.tvProgresso.text = getString(R.string.progresso_series, seriesConcluidas, selecionado.series)
        vinculacao.tvSituacao.setText(when {
            concluido -> R.string.execucao_concluida
            executando -> R.string.serie_em_andamento
            serieIniciada -> R.string.serie_pausada
            else -> R.string.orientacao_execucao
        })
        vinculacao.btnIniciar.setText(if (serieIniciada) R.string.retomar_serie else R.string.iniciar_serie)
        vinculacao.btnIniciar.isEnabled = !executando && !concluido
        vinculacao.btnConcluir.isEnabled = executando && !concluido
        vinculacao.btnIniciar.isVisible = !concluido
        vinculacao.btnConcluir.isVisible = !concluido
        vinculacao.btnVoltar.isVisible = concluido
    }

    override fun onPause() {
        pausarSerie()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        // Salva uma pausa, sem contar o tempo que a tela passa fora de uso.
        pausarSerie()
        outState.putInt("series_concluidas", seriesConcluidas)
        outState.putLong("tempo_acumulado", tempoAcumulado)
        outState.putBoolean("serie_iniciada", serieIniciada)
        super.onSaveInstanceState(outState)
    }

    private fun mostrarErro(mensagem: Int) {
        Toast.makeText(this, mensagem, Toast.LENGTH_LONG).show()
        finish()

    }
}
