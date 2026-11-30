#!/usr/bin/env python3
"""Verificacao estatica das rotas/elementos visuais criticos do FlangeGuard.

Nao substitui teste em navegador. Mantem os links originais de exportacao,
permissoes Thymeleaf e estruturas de pagina durante refinamentos visuais.
"""
from html.parser import HTMLParser
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
TEMPLATES = ROOT / "src/main/resources/templates"
STATIC = ROOT / "src/main/resources/static"


class Markup(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.h1 = 0
        self.main = 0
        self.links = []
        self.classes = []
        self.errors = []

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == "h1":
            self.h1 += 1
        elif tag == "main":
            self.main += 1
        if tag == "a":
            self.links.append(attrs.get("th:href", attrs.get("href", "")))
        for name in attrs.get("class", "").split():
            self.classes.append(name)


def parse(path):
    parser = Markup()
    parser.feed(path.read_text(encoding="utf-8"))
    parser.close()
    return parser


def validar():
    paginas = [
        "home/index.html",
        "flange/listagem.html",
        "funcionario/listagem.html",
        "funcionario/cadastro.html",
        "funcionario/alterar.html",
        "alerta/listagem.html",
        "analises/index.html",
        "relatorios/index.html",
        "guia.html",
    ]
    for arquivo in paginas:
        path = TEMPLATES / arquivo
        markup = parse(path)
        assert markup.main == 1, f"{arquivo}: esperado um elemento main"
        assert markup.h1 >= 1, f"{arquivo}: titulo principal h1 ausente"
        assert "theme.css" in path.read_text(encoding="utf-8"), f"{arquivo}: tema ausente"

    relatorios = parse(TEMPLATES / "relatorios/index.html")
    tipos = ("flanges", "funcionarios", "manutencoes", "ocorrencias", "alertas", "leituras")
    for tipo in tipos:
        assert any(f"/relatorios/exportar/{tipo}" in link for link in relatorios.links), (
            f"Exportacao {tipo} ausente"
        )

    # O Guia deve ter exatamente a mesma navegacao autenticada de outras telas,
    # preservando sua barra contextual, indice lateral, busca e impressao.
    guia = (TEMPLATES / "guia.html").read_text(encoding="utf-8")
    assert 'th:replace="~{fragments/menu :: menu}"' in guia, (
        "Guia sem menu compartilhado com o dashboard"
    )
    for elemento in ('id="guideSidebar"', 'id="openMenu"', 'id="printGuide"',
                     'id="guideSearch"', 'id="mobileOverlay"'):
        assert elemento in guia, f"Guia perdeu controle {elemento}"
    for arquivo in ('menu.css', 'menu.js', 'theme.css', 'theme.js', 'guia-nav.css'):
        assert arquivo in guia, f"Guia sem o recurso compartilhado {arquivo}"
    assert 'class="brand" href="#visao-geral"' not in guia, (
        "Guia voltou a apresentar menu superior duplicado"
    )

    menu = (TEMPLATES / "fragments/menu.html").read_text(encoding="utf-8")
    for rota in ("/flange/listagem", "/alertas", "/sensores", "/analises",
                 "/relatorios", "/funcionario/listagem", "/manutencao/listagem",
                 "/manutencao/cadastro", "/usuarios", "/unidades", "/guia"):
        assert rota in menu, f"Navegacao perdeu acesso a {rota}"
    assert "usuarioLogado.role.name() == 'ADMIN'" in menu, "Permissoes do menu ausentes"
    assert menu.count('class="nav-alert-counter"') == 2, (
        "Indicador de alertas precisa existir no menu desktop e mobile"
    )
    nav_script = (STATIC / "menu.js").read_text(encoding="utf-8")
    assert '"/api/monitoramento/resumo"' in nav_script
    assert 'credentials: "same-origin"' in nav_script
    assert 'link.dataset.updateFailed = "true"' in nav_script


    tema = (STATIC / "theme.css").read_text(encoding="utf-8")
    report = (STATIC / "relatorios.css").read_text(encoding="utf-8")
    for nome, css in (("theme.css", tema), ("relatorios.css", report),
                      ("guia-nav.css", (STATIC / "guia-nav.css").read_text(encoding="utf-8"))):
        assert css.count("{") == css.count("}"), f"{nome}: blocos CSS desbalanceados"
    # Painel de alertas e demonstracao sao visuais e nao persistem incidentes.
    dashboard = (TEMPLATES / "home/index.html").read_text(encoding="utf-8")
    for elemento in ('id="painel-monitoramento"', 'id="monitorEventFeed"',
                     'id="monitorCriticalBanner"', 'id="abrirSimulacao"',
                     'id="modalSimulacao"', 'id="encerrarSimulacao"'):
        assert elemento in dashboard, f"Controle do painel ausente: {elemento}"
    assert 'dashboard-monitoramento.css' in dashboard
    assert 'dashboard-simulacao.js' in dashboard
    assert 'th:if="${ehAdmin and !#lists.isEmpty(flanges)}"' in dashboard
    js_sim = (STATIC / "dashboard-simulacao.js").read_text(encoding="utf-8")
    assert "fetch('/api/monitoramento/eventos'" in js_sim
    assert "credentials: 'same-origin'" in js_sim
    assert "document.createElement" in js_sim
    assert "replaceChildren" in js_sim
    assert 'fetch(' in js_sim and "'POST'" not in js_sim
    css_sim = (STATIC / "dashboard-monitoramento.css").read_text(encoding="utf-8")
    assert css_sim.count("{") == css_sim.count("}")
    assert "prefers-reduced-motion:reduce" in css_sim
    assert "html[data-theme=\"light\"] .monitor-board" in css_sim
    # Flanges reais e simuladas compartilham a classificação visual.
    for nome in ('flangeAlertCount', 'flangeSelectionStatus', 'plant-alert-wave',
                 'fc-alert-icon', 'monitorConnectionStatus'):
        assert nome in dashboard, f"Recurso visual ausente: {nome}"
    assert 'data-visual-state=${flange.estadoVisual.codigo}' in dashboard
    # Informacoes de sensor: cadastro, primeira leitura e historico atrasado.
    estado_sensor = (ROOT / "src/main/java/com/pbe/soda_caustica_flanges/model/EstadoComunicacaoSensor.java").read_text(encoding="utf-8")
    for codigo in ("SEM_SENSOR", "NAO_INSTALADO", "AGUARDANDO_DADOS", "LEITURA_DESATUALIZADA", "INTEGRACAO_PENDENTE"):
        assert codigo in estado_sensor, f"Codigo de sensor nao encontrado: {codigo}"
        assert codigo in js_sim, f"Dashboard nao reconhece o status: {codigo}"
        assert codigo in css_sim, f"Falta aparencia para estado do sensor: {codigo}"
    assert 'SEM DADOS' in dashboard
    assert 'SEM LEITURA' not in dashboard

    assert "ordenarPorPrioridade" in js_sim
    assert "selecionar(id, origem)" in js_sim
    assert "simularEstado" in js_sim
    for animacao in ('@keyframes pulse-red', '@keyframes critical-glow',
                     '@keyframes alert-ring', '@keyframes critical-border-glow'):
        assert animacao in css_sim, f"Animacao ausente: {animacao}"


    assert 'html[data-theme="light"]' in tema and 'html[data-theme="dark"]' in tema
    # Regressões reais reportadas: barra azul com texto escuro e
    # formulários azuis com títulos invisíveis quando o tema está claro.
    assert 'html[data-theme="light"] .main-nav' in tema
    # A cor final do menu deve ser cinza-azulada, e nao o branco
    # introduzido pela revisao anterior. A ordem importa no CSS.
    assert 'background:#ffffff !important' in tema
    assert tema.rfind('background:#dbe3ed !important') > tema.rfind(
        'background:#ffffff !important'
    )
    assert 'FLANGEGUARD — MODO CLARO CINZA-ACO' in tema
    assert 'background:#cfd8e4' in tema
    assert 'fill:#cedae8' in tema
    # A navegacao usa o MESMO fragmento em todas as paginas de uso diario.
    for pagina in paginas:
        conteudo = (TEMPLATES / pagina).read_text(encoding="utf-8")
        assert 'fragments/menu :: menu' in conteudo, (
            f"{pagina}: deve usar o fragmento global em vez de duplicar o nav"
        )
        cabecalho = conteudo.split("</head>", 1)[0]
        assert "menu.css" in cabecalho and "theme.css" in cabecalho, (
            f"{pagina}: precisa carregar os estilos do menu e do tema"
        )
    # O ultimo conjunto de regras vence os estilos anteriores de cinza.
    # A superficie final do menu no tema claro e AZUL-CLARO em todas as telas.
    assert 'NAVEGACAO GLOBAL UNIFICADA' in tema
    assert 'background:linear-gradient(180deg,#d4e4f7 0%,#c7dbf3 100%) !important' in tema
    assert tema.rfind('background:linear-gradient(180deg,#d4e4f7') > tema.rfind(
        'background:#dbe3ed !important'
    )
    assert '--menu-panel:#e1ebf7' in tema
    # O dashboard carrega style.css, mas o Guia nao. A barra global precisa
    # explicitar as propriedades antes herdadas por seletores genericos "nav".
    menu_estilos = (STATIC / "menu.css").read_text(encoding="utf-8")
    assert "Isola a barra de regras globais" in menu_estilos
    barra = menu_estilos.split(".main-nav {", 1)[1].split("}", 1)[0]
    assert "margin: 0;" in barra and "padding: 0;" in barra
    assert ".main-nav .nav-primary { justify-content: center; flex-direction: row; }" in menu_estilos
    assert ".main-nav .nav-brand { padding: 0; }" in menu_estilos
    assert ".main-nav .nav-primary .nav-link" in menu_estilos


    # O mapa vetorial precisa de classes que respeitem as duas paletas;
    # as cores originais continuam funcionando no modo escuro.
    dashboard = (TEMPLATES / "home/index.html").read_text(encoding="utf-8")
    for classe in ("plant-background", "plant-pipe", "plant-pipe-detail",
                   "plant-node-name", "plant-node-status", "plant-footer"):
        assert f'class="{classe}"' in dashboard, (
            f"Mapa sem identidade tematizavel: {classe}"
        )
    assert 'html[data-theme="light"] body:has(.main-nav) main .card' in tema
    assert 'html[data-theme="light"] body:has(.main-nav) main .form-group label' in tema
    assert 'background:#fff8e8' in tema
    # Menus não podem permanecer simultaneamente expandidos.
    menu_js = (STATIC / "menu.js").read_text(encoding="utf-8")
    assert 'other.open = false' in menu_js
    assert 'event.key !== "Escape"' in menu_js
    # A área de FAQ empurra as demais perguntas ao expandir.
    guia_css = (STATIC / "guia-nav.css").read_text(encoding="utf-8")
    assert 'details.faq-item[open]>p' in guia_css
    assert 'position:static' in guia_css
    # Administradores podem atualizar os próprios dados profissionais
    # sem poder modificar seu papel de acesso nem a unidade.
    perfil = (TEMPLATES / "perfil/perfil.html").read_text(encoding="utf-8")
    assert 'th:action="@{/perfil/dados-profissionais}"' in perfil
    assert 'id="dados-profissionais"' in perfil
    assert 'th:object="${dadosProfissionaisDTO}"' in perfil

    assert '.relatorios-card' in report and '.relatorios-summary' in report
    print("Validação estática de interface: páginas, rotas, estrutura e CSS OK.")


if __name__ == "__main__":
    validar()
