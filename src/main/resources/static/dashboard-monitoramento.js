/* FlangeGuard · monitoramento de estados persistidos no servidor. */
(function () {
    'use strict';

    const CRITICOS = new Set(['VAZAMENTO', 'SUSPEITA', 'DANIFICADA', 'CRITICO', 'ADC_CRITICO','ADC_EMERGENCIA']);
    const PROBLEMAS = new Set(['VAZAMENTO', 'SUSPEITA', 'DANIFICADA', 'CRITICO',
        'FALHA_SENSOR', 'LEITURA_DESATUALIZADA', 'ATENCAO', 'ADC_ATENCAO','ADC_ADVERTENCIA', 'ADC_CRITICO','ADC_EMERGENCIA']);
    const CODIGOS = new Set([...PROBLEMAS, 'NORMAL', 'MANUTENCAO',
        'ADC_NORMAL', 'SEM_SENSOR', 'NAO_INSTALADO', 'AGUARDANDO_DADOS',
        'LEITURA_DESATUALIZADA', 'LEITURA_RECENTE', 'INTEGRACAO_PENDENTE']);

    // Logica pura usada tambem nos testes automatizados (Node.js).
    function prioridadeOrdenacao(estado) {
        return Number(estado?.prioridade) || 0;
    }
    function ordenarPorPrioridade(items) {
        return [...items].sort(function (a, b) {
            return prioridadeOrdenacao(b.estado) - prioridadeOrdenacao(a.estado)
                || a.ordemOriginal - b.ordemOriginal;
        });
    }
    if (typeof module !== 'undefined' && module.exports) {
        module.exports = {prioridadeOrdenacao, ordenarPorPrioridade, CRITICOS, PROBLEMAS};
    }
    if (typeof document === 'undefined') return;

    const board = document.getElementById('painel-monitoramento');
    if (!board) return;
    const lista = document.getElementById('dynamic-flange-list');
    const cards = Array.from(document.querySelectorAll('.dashboard-flange-card[data-flange-id]'));
    const mapa = Array.from(document.querySelectorAll('.plant-flange[data-flange-id]'));
    const cardsPorId = new Map(cards.map(el => [el.dataset.flangeId, el]));
    const mapaPorId = new Map(mapa.map(el => [el.dataset.flangeId, el]));
    const busca = document.getElementById('flangeSearch');

    const feed = document.getElementById('monitorEventFeed');
    const count = document.getElementById('monitorActiveCount');
    const countTitle = document.getElementById('monitorOverviewTitle');
    const badgeAlertas = document.getElementById('flangeAlertCount');
    const selectionStatus = document.getElementById('flangeSelectionStatus');
    const banner = document.getElementById('monitorCriticalBanner');
    const bannerTitle = document.getElementById('monitorCriticalTitle');
    const bannerDescription = document.getElementById('monitorCriticalDescription');
    const bannerTag = document.getElementById('monitorCriticalTag');
    const connectionLabel = document.getElementById('monitorConnectionStatus');

    const real = new Map();
    cards.forEach(function (card, index) {
        real.set(card.dataset.flangeId, {
            codigo: CODIGOS.has(card.dataset.visualState) ? card.dataset.visualState : 'NORMAL',
            rotulo: card.querySelector('.fc-pill')?.textContent?.trim() || 'NORMAL',
            mensagem: card.querySelector('.fc-condition-message')?.textContent?.trim() || '',
            prioridade: Number(card.dataset.priority) || 0,
            alertaAtivo: card.dataset.alarmActive === 'true'
        });
        card.dataset.originalIndex = String(index);
    });

    let totalReal = Number(board.dataset.alertasReais || 0);
    let idsReaisCentral = new Set();
    const estadosReaisCentral = new Map();
    let selecionada = null;
    let consultando = false;

    function elemento(tag, classe, valor) {
        const node = document.createElement(tag);
        if (classe) node.className = classe;
        if (valor !== undefined) node.textContent = String(valor);
        return node;
    }
    function estadoEfetivo(id) {
        const atual = real.get(id);
        const central = estadosReaisCentral.get(id);
        if (central || atual?.alertaAtivo || (atual?.prioridade || 0) >= 75) {
            if (!central) return atual;
            return atual && atual.prioridade >= central.prioridade && (atual.alertaAtivo || atual.prioridade >= 75) ? atual : central;
        }
        return atual || {codigo:'AGUARDANDO_DADOS', rotulo:'ESTADO INDISPONÍVEL',
            mensagem:'Status não disponível', prioridade:0, alertaAtivo:false};
    }
    document.addEventListener('flangeguard:alarmes-atualizados', function (event) {
        estadosReaisCentral.clear();
        for (const a of event.detail.reais || []) {
            if (a.teste || !a.ativo || a.flangeId == null) continue;
            const id = String(a.flangeId);
            const codigo = {VAZAMENTO_CONFIRMADO:'VAZAMENTO',SUSPEITA_VAZAMENTO:'SUSPEITA',FALHA_COMUNICACAO:'FALHA_SENSOR'}[a.tipo] || 'CRITICO';
            const prioridade = {VAZAMENTO:100,SUSPEITA:90,CRITICO:85,FALHA_SENSOR:75}[codigo];
            const rotulo = {VAZAMENTO:'VAZAMENTO CONFIRMADO',SUSPEITA:'POSSÍVEL VAZAMENTO',CRITICO:'ALERTA CRÍTICO',FALHA_SENSOR:'FALHA DE SENSOR'}[codigo];
            const estado = {codigo,prioridade,rotulo,mensagem:'Ocorrência real registrada · '+a.rotuloEstado+'. Consulte a central.',alertaAtivo:true};
            if (!estadosReaisCentral.has(id) || estadosReaisCentral.get(id).prioridade < prioridade) estadosReaisCentral.set(id,estado);
        }
        idsReaisCentral = new Set(estadosReaisCentral.keys());
        renderizar();
    });
    function nomeFlange(id) {
        return cardsPorId.get(id)?.querySelector('.fc-code')?.textContent?.trim() || 'Flange';
    }
    function aplicarVisual(id) {
        const estado = estadoEfetivo(id);
        const card = cardsPorId.get(id);
        const group = mapaPorId.get(id);
        if (!card || !group) return;
        const codigo = CODIGOS.has(estado.codigo) ? estado.codigo : 'NORMAL';
        for (const node of [card, group]) {
            node.dataset.visualState = codigo;
            node.dataset.priority = String(estado.prioridade || 0);
            node.classList.toggle('is-selected', selecionada === id);
            node.setAttribute('aria-pressed', String(selecionada === id));
            node.setAttribute('aria-label', 'Localizar ' + nomeFlange(id) + ': ' + estado.rotulo
                + ', dado registrado');
        }
        const tituloMapa = group.querySelector('.plant-node-status');
        if (tituloMapa) tituloMapa.textContent = estado.rotulo;
        const pill = card.querySelector('.fc-pill');
        if (pill) pill.textContent = estado.rotulo;
        const mensagem = card.querySelector('.fc-condition-message');
        if (mensagem) mensagem.textContent = estado.mensagem;
        card.dataset.alarmActive = String(Boolean(estado.alertaAtivo));
        group.dataset.alarmActive = card.dataset.alarmActive;
    }
    function ordenarLista() {
        if (!lista) return;
        const ordenados = ordenarPorPrioridade(cards.map(card => ({
            card,
            estado: estadoEfetivo(card.dataset.flangeId),
            ordemOriginal: Number(card.dataset.originalIndex) || 0
        }))).map(i => i.card);
        const existentes = Array.from(lista.querySelectorAll(':scope > .dashboard-flange-card'));
        if (!ordenados.every((card, idx) => card === existentes[idx])) {
            const scrollTop = lista.scrollTop;
            const vazio = document.getElementById('flangeSearchEmpty');
            ordenados.forEach(card => lista.insertBefore(card, vazio || null));
            lista.scrollTop = scrollTop;
        }
    }
    function atualizarIndicadores() {
        const emAlerta = Array.from(real.values()).filter(item => PROBLEMAS.has(item.codigo)).length;
        if (badgeAlertas) {
            badgeAlertas.textContent = 'Em alerta: ' + emAlerta;
            badgeAlertas.dataset.hasAlert = String(emAlerta > 0);
        }
        if (count) count.textContent = String(totalReal);
        if (countTitle) countTitle.textContent = totalReal > 0
            ? (totalReal === 1 ? 'Ocorrência operacional ativa' : 'Ocorrências operacionais ativas')
            : 'Nenhuma ocorrência operacional ativa';
    }
    function atualizarBanner() {
        const estadosReais = Array.from(real.values());
        const existeReal = totalReal > 0 || estadosReais.some(item => item.alertaAtivo) || estadosReaisCentral.size > 0;
        const criticoReal = [...estadosReais,...estadosReaisCentral.values()].some(item => CRITICOS.has(item.codigo));
        const somenteFalha = existeReal && !criticoReal;
        if (banner) {
            banner.hidden = !existeReal;
            banner.classList.toggle('is-warning', somenteFalha);
        }
        board.classList.toggle('has-real-alert', existeReal && criticoReal);

        if (existeReal) {
            if (bannerTitle) bannerTitle.textContent = criticoReal
                ? 'ATENÇÃO — ocorrência crítica registrada'
                : 'ATENÇÃO — registro de falha ou anormalidade';
            if (bannerDescription) bannerDescription.textContent = criticoReal
                ? 'Condição registrada que requer avaliação. Sinais automáticos não comprovam vazamento de soda cáustica.'
                : 'Verifique o sensor, a comunicação e a ocorrência; não há confirmação de vazamento.';
            if (bannerTag) bannerTag.textContent = 'DADO REGISTRADO';
        }
    }
    function renderizar() {
        cards.forEach(card => aplicarVisual(card.dataset.flangeId));
        ordenarLista();
        atualizarIndicadores();
        atualizarBanner();
        if (busca) busca.dispatchEvent(new Event('input', {bubbles:true}));
    }
    function selecionar(id, origem) {
        const card = cardsPorId.get(id);
        const group = mapaPorId.get(id);
        if (!card || !group) return;
        selecionada = id;
        if (card.hidden && busca) {
            busca.value = '';
            busca.dispatchEvent(new Event('input', {bubbles:true}));
        }
        cards.forEach(item => {
            const selecionado = item.dataset.flangeId === id;
            item.classList.toggle('is-selected', selecionado);
            item.setAttribute('aria-pressed', String(selecionado));
        });
        mapa.forEach(item => {
            const selecionado = item.dataset.flangeId === id;
            item.classList.toggle('is-selected', selecionado);
            item.setAttribute('aria-pressed', String(selecionado));
        });
        if (selectionStatus) selectionStatus.textContent =
            nomeFlange(id) + ' · ' + estadoEfetivo(id).rotulo + ' · ponto destacado no mapa.';
        if (origem === 'mapa') {
            card.scrollIntoView({block:'nearest', inline:'nearest', behavior:'smooth'});
            card.focus({preventScroll:true});
        } else {
            const container = document.querySelector('.map-viewport');
            if (container) {
                const area = container.getBoundingClientRect();
                const alvo = group.getBoundingClientRect();
                container.scrollBy({left:(alvo.left + alvo.right - area.left - area.right)/2,
                    behavior:'smooth'});
            }
        }
    }
    function ligarSelecao(node, origem) {
        const id = node.dataset.flangeId;
        node.addEventListener('click', () => selecionar(id, origem));
        node.addEventListener('keydown', function (event) {
            if (event.key === 'Enter' || event.key === ' ') {
                event.preventDefault();
                selecionar(id, origem);
            }
        });
    }
    cards.forEach(card => ligarSelecao(card, 'lista'));
    mapa.forEach(node => ligarSelecao(node, 'mapa'));

    function mostrarEventos(eventos) {
        if (!feed || !Array.isArray(eventos)) return;
        const fragmento = document.createDocumentFragment();
        if (!eventos.length) {
            fragmento.append(elemento('p','monitor-empty',
                'Não há ocorrências individuais registradas. Isso não confirma segurança operacional.'));
        } else {
            eventos.slice(0,6).forEach(function (evento) {
                const item = elemento('article','monitor-event '
                    +(evento.ativo ? 'is-active':'is-resolved'));
                const dot = elemento('span','monitor-event-indicator');
                dot.setAttribute('aria-hidden','true');
                const body = elemento('div','monitor-event-body');
                const top = elemento('div','monitor-event-top');
                top.append(
                    elemento('strong','',evento.nomeFlange || 'Flange não vinculada'),
                    elemento('time','',evento.dataHora || '—'));
                body.append(top,
                    elemento('p','',evento.descricao || 'Ocorrência em verificação'),
                    elemento('span','monitor-event-status',
                        evento.situacao || (evento.ativo ? 'Alerta ativo':'Normalizado')));
                item.append(dot,body);
                fragmento.append(item);
            });
        }
        feed.replaceChildren(fragmento);
    }

    async function consultarEstados() {
        if (consultando || document.hidden) return;
        consultando = true;
        try {
            const resposta = await fetch('/api/monitoramento/eventos', {
                credentials: 'same-origin', cache: 'no-store',
                headers:{Accept:'application/json'}
            });
            if (!resposta.ok) throw new Error('Consulta indisponível');
            const dados = await resposta.json();
            if (!Array.isArray(dados.estadosFlanges)) {
                throw new Error('Sem dados de estados das flanges');
            }
            totalReal = Number(dados.totalAlertasAtivos) || 0;
            const recebidos = new Map();
            dados.estadosFlanges.forEach(function (estado) {
                const id = String(estado.flangeId);
                if (!cardsPorId.has(id) || !CODIGOS.has(estado.codigo)) return;
                recebidos.set(id, {
                    codigo:estado.codigo,
                    rotulo:typeof estado.rotulo === 'string' ? estado.rotulo:'VERIFICAR',
                    mensagem:typeof estado.mensagem === 'string' ? estado.mensagem:'',
                    prioridade:Number(estado.prioridade) || 0,
                    alertaAtivo:Boolean(estado.alertaAtivo)
                });
            });
            // Somente estados das flanges visiveis sao usados; nao inventar
            // flanges novas se o cadastro mudar ate o proximo reload.
            recebidos.forEach((value,id) => real.set(id,value));
            if (Array.isArray(dados.inventario)) {
                for (const item of dados.inventario) {
                    const card = cardsPorId.get(String(item.flangeId));
                    if (!card) continue;
                    const count = card.querySelector('.fc-sensor-count');
                    const types = card.querySelector('.fc-sensor-types');
                    const equipment = card.querySelector('.fc-sensor-equipment');
                    const communication = card.querySelector('.fc-sensor-communication');
                    if (count) count.textContent = item.total + ' sensor(es) cadastrado(s) · ' + item.instalados + ' instalado(s)';
                    if (types) { types.hidden = !item.tipos; types.textContent = item.tipos ? 'Tipos: ' + item.tipos : ''; }
                    if (equipment) { equipment.hidden = !item.equipamentos; equipment.textContent = item.equipamentos || ''; }
                    if (communication) { communication.hidden = !item.comunicacao; communication.textContent = item.comunicacao || ''; }
                    const reading = mapaPorId.get(String(item.flangeId))?.querySelector('.plant-node-reading');
                    if (reading) {
                        const faixa = ['ATENCAO','ELEVADA'].includes(item.faixaAdc) ? item.faixaAdc : '';
                        reading.dataset.faixaAdc=faixa;
                        reading.textContent = item.valorBruto != null ? 'ADC ' + item.valorBruto : item.ultimaTemperatura == null ? 'SEM DADOS' :
                            Number(item.ultimaTemperatura).toLocaleString('pt-BR',{minimumFractionDigits:1,maximumFractionDigits:1}) + ' °C';
                        if(faixa && item.valorBruto != null) reading.textContent += ' · ' + (faixa==='ELEVADA'?'ELEVADA':'ATENÇÃO');
                    }
                    if (equipment) equipment.title = item.ultimaAmostraEm ? 'Última amostra bruta: ' + new Date(item.ultimaAmostraEm).toLocaleString('pt-BR') : item.ultimaLeituraEm
                        ? 'Última leitura válida: ' + new Date(item.ultimaLeituraEm).toLocaleString('pt-BR') : 'Nenhuma leitura válida';
                }
                const totais = {
                    dashboardNormais: dados.estadosFlanges.filter(e=>['NORMAL','ADC_NORMAL'].includes(e.codigo)).length,
                    dashboardAtencao: dados.estadosFlanges.filter(e=>['ATENCAO','ADC_ATENCAO','ADC_ADVERTENCIA'].includes(e.codigo)).length,
                    dashboardCriticas: dados.estadosFlanges.filter(e=>CRITICOS.has(e.codigo)).length,
                    dashboardSensoresTotal: Number(dados.totalSensores) || 0,
                    dashboardSensoresInstalados: Number(dados.totalSensoresInstalados) || 0,
                    dashboardFlangesSemSensor: dados.inventario.filter(i=>Number(i.total)===0).length
                };
                for (const [id, valor] of Object.entries(totais)) {
                    const el = document.getElementById(id); if (el) el.textContent = String(valor);
                }
            }
            mostrarEventos(dados.eventos);
            board.dataset.alertasReais = String(totalReal);
            board.dataset.conexao = 'ok';
            if (connectionLabel) connectionLabel.textContent = 'Dados atualizados automaticamente.';
            renderizar();
        } catch (error) {
            board.dataset.conexao = 'falha';
            if (connectionLabel) connectionLabel.textContent =
                'Conexão indisponível. Exibindo a última informação recebida; não presuma estado normal.';
        } finally {
            consultando = false;
        }
    }
    renderizar();
    consultarEstados();
    window.setInterval(consultarEstados,3000);
    document.addEventListener('visibilitychange',function () {
        if (!document.hidden) consultarEstados();
    });
})();
