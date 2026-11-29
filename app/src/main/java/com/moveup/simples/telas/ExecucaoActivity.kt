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
        //O Chronometer mostra a diferença entre o relogio atual e sua base
        vinculacao.cronometro.base = SystemClock.elapsedRealtime() - tempoAcumulado
        vinculacao.barraTitulo.setNavigationOnClickListener { finish() }
        vinculacao.btnIniciar.setOnClickListener { iniciarSerie() }
        vinculacao.btnConcluir.setOnClickListener { concluirSerie() }
        vinculacao.btnVoltar.setOnClickListener { finish() }
        carregarExercicio()
    }

    // pega o exercício pelo id recebido da tela de detalhes e preenche a interface
    private fun carregarExercicio() {
        vinculacao.rolagem.isVisible = false
        lifecycleScope.launch {
            try {
                // se a Intent nao trouxer o id usa 0 que não corresponde a um cadastro valido
                val id = intent.getLongExtra(DetalhesActivity.CHAVE_ID, 0)
                //this@ExecucaoActivity identifica a Activity dentro do bloco da coroutine
                val selecionado = BancoDados.obterInstancia(this@ExecucaoActivity)
                    .exercicioDao().buscarPorId(id)
                if (selecionado == null) {
                    mostrarErro(R.string.exercicio_nao_encontrado)
                    // Encerra apenas o bloco launch sem continuar o preenchimento da tela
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
        // impede inícios repetidos e novas séries depois que a meta já foi alcançada
        if (executando || seriesConcluidas >= selecionado.series) return
        // se uma série nova começa em zero a série pausada mantém seu tempo acumulado
        if (!serieIniciada) tempoAcumulado = 0L
        serieIniciada = true
        executando = true
        // elapsedRealtime é um relógio monotônico em milissegundos
        // subtrai os segundos acumulados faz o visor retoma a contagem
        vinculacao.cronometro.base = SystemClock.elapsedRealtime() - tempoAcumulado
        vinculacao.cronometro.start()
        atualizarControles()
    }

    //guarda o tempo realizado e para a tela
    private fun pausarSerie() {
        if (!executando) return
        // calcula o tempo pela diferença de instantes sem depender da quantidade de atualizações da tela
        tempoAcumulado = SystemClock.elapsedRealtime() - vinculacao.cronometro.base
        vinculacao.cronometro.stop()
        executando = false
        atualizarControles()
    }

    // O usuario conta as repetiçoes e confirma a conclusão de uma série inteira noo botao
    private fun concluirSerie() {
        val selecionado = exercicio ?: return
        // só contabiliza uma série em andamento
        if (!executando || seriesConcluidas >= selecionado.series) return
        pausarSerie()
        //++ soma uma série
        seriesConcluidas++
        serieIniciada = false   //zera
        atualizarControles()
    }

    //centraliza as mensagens e os estados dos bnts para manter a interface coerente com a sessão
    private fun atualizarControles() {
        val selecionado = exercicio ?: return
        val concluido = seriesConcluidas >= selecionado.series
        vinculacao.tvProgresso.text = getString(R.string.progresso_series, seriesConcluidas, selecionado.series)
        // when escolhe a mensagem conclusao execuçao pausa ou orientaçao para começar
        vinculacao.tvSituacao.setText(when {
            concluido -> R.string.execucao_concluida
            executando -> R.string.serie_em_andamento
            serieIniciada -> R.string.serie_pausada
            else -> R.string.orientacao_execucao
        })
        vinculacao.btnIniciar.setText(if (serieIniciada) R.string.retomar_serie else R.string.iniciar_serie)
        //  controla se o bt aceita interação
        vinculacao.btnIniciar.isEnabled = !executando && !concluido
        vinculacao.btnConcluir.isEnabled = executando && !concluido

        //  controla a exibiçao ao finalizar oferece somente o bnt de voltar
        vinculacao.btnIniciar.isVisible = !concluido
        vinculacao.btnConcluir.isVisible = !concluido
        vinculacao.btnVoltar.isVisible = concluido
    }

    // caso ficar em  segundo plano pausa sem concluir a série
    override fun onPause() {
        pausarSerie()
        super.onPause()
    }

    // Guarda o estado para uma possível recriação da Activity obs: tava bugando em tela horizontal
    override fun onSaveInstanceState(outState: Bundle) {
        pausarSerie()
        // usa o bundle guarda pares de chave e valor que nap é histórico permanente nem atualização do Room
        outState.putInt("series_concluidas", seriesConcluidas)
        outState.putLong("tempo_acumulado", tempoAcumulado)
        outState.putBoolean("serie_iniciada", serieIniciada)
        super.onSaveInstanceState(outState)
    }

    // recebe o id de um recurso de texto, mostra um aviso temporario e encerra a tela
    private fun mostrarErro(mensagem: Int) {
        Toast.makeText(this, mensagem, Toast.LENGTH_LONG).show()
        finish()

    }
}
