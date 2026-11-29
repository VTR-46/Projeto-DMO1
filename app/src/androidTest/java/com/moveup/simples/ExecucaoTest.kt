package com.moveup.simples

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.Button
import android.widget.Chronometer
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moveup.simples.dados.BancoDados
import com.moveup.simples.modelo.Exercicio
import com.moveup.simples.telas.DetalhesActivity
import com.moveup.simples.telas.ExecucaoActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExecucaoTest {
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val dao = BancoDados.obterInstancia(contexto).exercicioDao()
    private val ids = mutableListOf<Long>()

    @After fun limparExercicios() = runBlocking {
        ids.forEach { dao.excluir(it) }
    }

    private fun cadastrar(series: Int): Long = runBlocking {
        dao.inserir(Exercicio(nome = "Teste de execução", series = series,
            repeticoes = 12, imagemUri = "")).also { ids.add(it) }
    }

    private fun abrir(id: Long): ActivityScenario<ExecucaoActivity> {
        val intencao = Intent(contexto, ExecucaoActivity::class.java)
            .putExtra(DetalhesActivity.CHAVE_ID, id)
        return ActivityScenario.launch<ExecucaoActivity>(intencao).also { aguardarCarregamento(it) }
    }

    private fun aguardarCarregamento(tela: ActivityScenario<ExecucaoActivity>) {
        val limite = SystemClock.elapsedRealtime() + 5000
        var carregou = false
        while (!carregou && SystemClock.elapsedRealtime() < limite) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            tela.onActivity { carregou = it.findViewById<TextView>(R.id.tv_nome).text.isNotEmpty() }
            if (!carregou) SystemClock.sleep(25)
        }
        assertTrue("O exercício deve carregar", carregou)
    }

    private fun aguardarFechamento(tela: ActivityScenario<ExecucaoActivity>) {
        val limite = SystemClock.elapsedRealtime() + 5000
        while (tela.state != Lifecycle.State.DESTROYED && SystemClock.elapsedRealtime() < limite) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            SystemClock.sleep(25)
        }
        assertEquals(Lifecycle.State.DESTROYED, tela.state)
    }

    @Test fun tresSeriesSemContagemDuplicadaNemAlterarCadastro() {
        val id = cadastrar(3)
        abrir(id).use { tela ->
            tela.onActivity { atividade ->
                val iniciar = atividade.findViewById<Button>(R.id.btn_iniciar)
                val concluir = atividade.findViewById<Button>(R.id.btn_concluir)
                val progresso = atividade.findViewById<TextView>(R.id.tv_progresso)
                assertFalse(concluir.isEnabled)
                concluir.performClick()
                assertEquals(atividade.getString(R.string.progresso_series, 0, 3), progresso.text)
                repeat(3) { indice ->
                    iniciar.performClick()
                    iniciar.performClick()
                    assertFalse(iniciar.isEnabled)
                    concluir.performClick()
                    concluir.performClick()
                    assertEquals(atividade.getString(R.string.progresso_series, indice + 1, 3), progresso.text)
                }
                assertEquals(atividade.getString(R.string.execucao_concluida),
                    atividade.findViewById<TextView>(R.id.tv_situacao).text)
                assertFalse(iniciar.isEnabled)
                assertFalse(concluir.isEnabled)
                assertEquals(android.view.View.VISIBLE, atividade.findViewById<Button>(R.id.btn_voltar).visibility)
            }
        }
        runBlocking { assertEquals(3, dao.buscarPorId(id)?.series) }
        abrir(id).use { tela ->
            tela.onActivity {
                assertEquals(it.getString(R.string.progresso_series, 0, 3),
                    it.findViewById<TextView>(R.id.tv_progresso).text)
            }
        }
    }

    @Test fun rotacaoPreservaProgressoETempoDaSeriePausada() {
        abrir(cadastrar(3)).use { tela ->
            tela.onActivity {
                it.findViewById<Button>(R.id.btn_iniciar).performClick()
                it.findViewById<Button>(R.id.btn_concluir).performClick()
                it.findViewById<Button>(R.id.btn_iniciar).performClick()
                it.findViewById<Chronometer>(R.id.cronometro).base = SystemClock.elapsedRealtime() - 5000
            }
            tela.recreate()
            aguardarCarregamento(tela)
            tela.onActivity {
                assertEquals(it.getString(R.string.progresso_series, 1, 3),
                    it.findViewById<TextView>(R.id.tv_progresso).text)
                assertEquals(it.getString(R.string.retomar_serie), it.findViewById<Button>(R.id.btn_iniciar).text)
                assertFalse(it.findViewById<Button>(R.id.btn_concluir).isEnabled)
                it.findViewById<Button>(R.id.btn_iniciar).performClick()
                assertTrue(SystemClock.elapsedRealtime() - it.findViewById<Chronometer>(R.id.cronometro).base >= 5000)
                it.findViewById<Button>(R.id.btn_concluir).performClick()
                it.findViewById<Button>(R.id.btn_iniciar).performClick()
                assertTrue(SystemClock.elapsedRealtime() - it.findViewById<Chronometer>(R.id.cronometro).base < 1000)
            }
        }
    }

    @Test fun segundoPlanoPausaEUmaSerieFinalizaExercicio() {
        abrir(cadastrar(1)).use { tela ->
            tela.onActivity { it.findViewById<Button>(R.id.btn_iniciar).performClick() }
            tela.moveToState(Lifecycle.State.STARTED)
            tela.moveToState(Lifecycle.State.RESUMED)
            tela.onActivity {
                assertEquals(it.getString(R.string.retomar_serie), it.findViewById<Button>(R.id.btn_iniciar).text)
                assertFalse(it.findViewById<Button>(R.id.btn_concluir).isEnabled)
                it.findViewById<Button>(R.id.btn_iniciar).performClick()
                it.findViewById<Button>(R.id.btn_concluir).performClick()
                assertEquals(it.getString(R.string.progresso_series, 1, 1),
                    it.findViewById<TextView>(R.id.tv_progresso).text)
                it.findViewById<Button>(R.id.btn_voltar).performClick()
            }
            aguardarFechamento(tela)
        }
    }

    @Test fun exercicioInexistenteFechaTela() {
        val intencao = Intent(contexto, ExecucaoActivity::class.java)
            .putExtra(DetalhesActivity.CHAVE_ID, -1L)
        ActivityScenario.launch<ExecucaoActivity>(intencao).use { tela ->
            aguardarFechamento(tela)
        }
    }
}
