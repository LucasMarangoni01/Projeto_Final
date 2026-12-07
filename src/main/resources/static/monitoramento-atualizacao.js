(function () {
    'use strict';

    const area = document.getElementById('monitoramento-auto');
    if (!area) return;

    const indicador = document.getElementById('monitoramento-status');
    const aviso = document.getElementById('monitoramento-novidade');
    const badge = document.getElementById('badge');
    let referencia = null;
    let consultando = false;
    let totalOperacional = null, telemetria = null;
    function atualizarBadge(){
        if(!badge || totalOperacional===null)return;
        const total=totalOperacional+Number(telemetria?.ativos||0);
        const incompleto=!telemetria||telemetria.indisponivel||telemetria.naoAvaliado;
        badge.textContent=total>0? total+(total===1?' alerta ativo':' alertas ativos'):incompleto?'Sem alertas registrados · avaliação incompleta':'Nenhum alerta ativo registrado';
        badge.classList.toggle('al-b',total>0);
        badge.classList.remove('ok-b');
    }
    document.addEventListener('flangeguard:telemetria-atualizada',e=>{telemetria=e.detail;atualizarBadge();});

    async function consultar() {
        if (consultando || document.hidden) return;
        consultando = true;
        try {
            const resposta = await fetch('/api/monitoramento/resumo', {
                credentials: 'same-origin',
                cache: 'no-store',
                headers: {'Accept': 'application/json'}
            });
            if (!resposta.ok) throw new Error('Consulta indisponível');
            const dados = await resposta.json();
            const estado = JSON.stringify([dados.alertasAtivos, dados.ultimaLeituraEm]);
            const total = Number(dados.alertasAtivos) || 0;
            const inicial = Number(area.dataset.alertas || 0);
            const mudou = referencia === null ? total !== inicial : referencia !== estado;
            // Sempre alinhar a contagem com o servidor, inclusive na primeira consulta.
            totalOperacional=total;
            atualizarBadge();
            if (mudou && aviso) {
                aviso.hidden = false;
                aviso.textContent = total > 0
                    ? 'Novas informações de monitoramento. Abrir painel atualizado'
                    : 'Dados atualizados. Recarregar painel';
            }
            referencia = estado;
            if (indicador) indicador.textContent =
                'Consulta periódica ativa. Última verificação: ' + new Date().toLocaleTimeString('pt-BR');
        } catch (e) {
            if (indicador) {
                indicador.textContent = 'Não foi possível consultar atualizações. Verifique a conexão.';
            }
        } finally {
            consultando = false;
        }
    }

    consultar();
    setInterval(consultar, 7000);
    document.addEventListener('visibilitychange', function () {
        if (!document.hidden) consultar();
    });
})();
