package com.jonas.maomovie

/**
 * Texto do aviso legal exibido no primeiro uso e na tela Sobre/Configurações.
 * O mesmo conteúdo fica em DISCLAIMER.md na raiz do repositório.
 */
object Disclaimer {
    val fullText: String = """
        O MaouMovie é um aplicativo gratuito e de código aberto que apenas organiza e exibe links, catálogos e metadados de filmes e séries fornecidos por fontes públicas de terceiros.

        • O aplicativo não hospeda, armazena, transmite nem distribui nenhum arquivo de vídeo ou legenda.
        • Não temos vínculo, patrocínio ou controle sobre as fontes externas (Pobreflix, StartFlix, TopCine e players incorporados), que podem mudar, sair do ar ou remover conteúdo a qualquer momento.
        • Todo o conteúdo acessado por meio das fontes é de responsabilidade de seus respectivos provedores e direitos autorais. Verifique a legalidade do acesso na sua região.
        • Favoritos, progresso e backups ficam apenas no seu aparelho; o app não possui login, conta ou servidor próprio.
        • O aplicativo é fornecido "como está", sem garantias de disponibilidade, precisão ou adequação a um fim específico.

        Ao continuar, você declara estar ciente dessas condições e concorda em usar o aplicativo de forma legal e pessoal.
    """.trimIndent()

    const val SHORT_SUMMARY =
        "O MaouMovie apenas organiza links e metadados de fontes públicas de terceiros. " +
            "Não hospeda nem distribui vídeos. O conteúdo é de responsabilidade das fontes externas."
}
