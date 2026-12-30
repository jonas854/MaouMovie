package com.jonas.maomovie

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.jonas.maomovie.source.StreamOption

/**
 * Reprodução leve: Intent ACTION_VIEW genérico para o player escolhido pelo Android.
 * Sem ExoPlayer/Media3 — APK pequeno e player é o do usuário.
 *
 * Headers da opção são enviados nos extras conhecidos pelos players Android
 * compatíveis; fontes com URL final assinada seguem funcionando.
 */
object Player {
    /** Retorna null se abriu; senão a mensagem amigável pra UI. */
    fun open(context: Context, option: StreamOption, title: String): String? {
        val safeUrl = try {
            UrlPolicy.requireAllowedHttps(option.url, resolveDns = false).toString()
        } catch (e: Exception) {
            DebugLog.w("Player", "external_blocked host=${DebugLog.hostOf(option.url)}")
            return "Link de vídeo inválido ou inseguro."
        }
        DebugLog.d("Player", "external_open kind=${option.mediaKind} host=${DebugLog.hostOf(safeUrl)}")
        val uri = Uri.parse(safeUrl)
        // Página de player web (ex.: Pobreflix atual pede verificação humana):
        // abre no navegador em vez do player de vídeo.
        if (option.mediaKind == "webpage" || safeUrl.startsWith("http") && !option.isHls &&
            !safeUrl.lowercase().let { it.contains(".mp4") || it.contains(".mkv") || it.contains(".m3u8") || it.contains(".webm") }
        ) {
            return try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, uri).apply {
                        putExtra("title", title)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                null
            } catch (e: Exception) {
                "Não consegui abrir o navegador: ${e.message ?: "erro desconhecido"}"
            }
        }
        fun applyHeaders(intent: Intent) {
            val opts = arrayListOf<String>()
            option.referer.takeIf { it.isNotBlank() }?.let { ref ->
                opts += "--http-referrer=$ref"
                intent.putExtra("http-referer", ref)
            }
            option.userAgent.takeIf { it.isNotBlank() }?.let { ua ->
                opts += "--http-user-agent=$ua"
            }
            if (opts.isNotEmpty()) intent.putStringArrayListExtra("options", opts)
            intent.putExtra("title", title)
        }

        val generic = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/*")
            applyHeaders(this)
        }
        try {
            context.startActivity(Intent.createChooser(generic, title).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
            return null
        } catch (e: ActivityNotFoundException) {
            return "Nenhum player de vídeo encontrado no celular."
        } catch (e: Exception) {
            return "Não consegui abrir o player: ${e.message ?: "erro desconhecido"}"
        }
    }
}
