package br.com.bloise.limparaw

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainViewModel : ViewModel() {
    var files by mutableStateOf(listOf<DriveFile>())
        private set
    var selected by mutableStateOf(setOf<String>())
        private set
    var busy by mutableStateOf(false)
        private set
    var status by mutableStateOf("Conecte sua conta para buscar os arquivos.")

    private var token: String? = null

    val connected get() = token != null

    fun load(newToken: String) {
        if (busy) return
        token = newToken
        busy = true
        files = emptyList()
        selected = emptySet()
        viewModelScope.launch {
            try {
                files = DriveApi.listRaw(newToken) { scanned, found ->
                    status = "Lendo o Drive: $scanned arquivos, $found RAW"
                }
                status = "${files.size} arquivos RAW/NEF (${formatSize(files.sumOf { it.size })})"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = "Falha ao listar: ${e.message}. Toque em Atualizar."
            } finally {
                busy = false
            }
        }
    }

    fun toggle(id: String) {
        if (busy) return
        selected = if (id in selected) selected - id else selected + id
    }

    fun toggleAll() {
        if (busy) return
        val all = files.filter { it.canTrash }.map { it.id }.toSet()
        selected = if (selected == all) emptySet() else all
    }

    fun trashSelected() {
        val current = token ?: return
        if (busy) return
        val ids = selected.toList()
        busy = true
        viewModelScope.launch {
            var ok = 0
            var failed = 0
            try {
                for ((index, id) in ids.withIndex()) {
                    status = "Movendo ${index + 1} de ${ids.size}"
                    try {
                        DriveApi.trash(current, id)
                        files = files.filterNot { it.id == id }
                        selected = selected - id
                        ok++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: DriveException) {
                        failed++
                        if (e.code == 401) break // token expirado
                    } catch (e: Exception) {
                        failed++
                    }
                }
                val pending = ids.size - ok - failed
                status = "$ok na lixeira, $failed com falha, $pending não processados." +
                    if (failed > 0) " Toque em Atualizar e tente de novo." else ""
            } finally {
                busy = false
            }
        }
    }
}

fun formatSize(bytes: Long): String =
    if (bytes >= 1L shl 30) "%.2f GB".format(bytes / (1L shl 30).toDouble())
    else "%.1f MB".format(bytes / (1L shl 20).toDouble())
