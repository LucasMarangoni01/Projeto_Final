document.addEventListener("DOMContentLoaded", function () {
    const busca = document.getElementById("sensorSearch");
    const filtro = document.getElementById("sensorFiltro");
    const linhas = Array.from(document.querySelectorAll("[data-sensor-row]"));
    const vazio = document.getElementById("sensorSearchEmpty");
    function filtrar() {
        const termo = (busca?.value || "").trim().toLocaleLowerCase("pt-BR");
        const categoria = filtro?.value || "ativos";
        let encontrados = 0;
        linhas.forEach(linha => {
            const vinculo = linha.dataset.vinculo;
            const corresponde = categoria === "todos" || (categoria === "ativos" ? vinculo !== "arquivado" : categoria === vinculo);
            linha.hidden = !corresponde || !linha.textContent.toLocaleLowerCase("pt-BR").includes(termo);
            if (!linha.hidden) encontrados++;
        });
        if (vazio) vazio.hidden = encontrados > 0 || !linhas.length;
    }
    busca?.addEventListener("input",filtrar);
    filtro?.addEventListener("change",filtrar);
    filtrar();
    for(const form of document.querySelectorAll('[data-adc-form]')){
        const campos=['aviso','advertencia','elevado','emergencia'].map(n=>form.elements[n]);
        const erro=form.querySelector('[data-adc-error]');
        function validar(){
            const v=campos.map(c=>c.value===''?NaN:Number(c.value));
            const ok=v.every(Number.isInteger)&&v[0]>=20&&v[3]<=1023&&v.slice(1).every((n,i)=>n-v[i]>=21);
            campos.forEach((c,i)=>{form.querySelector('[data-adc-end="'+c.name+'"]').textContent=Number.isFinite(v[i])?v[i]-1:'—';});
            erro.textContent=ok?'Faixas válidas.':'Quatro inícios crescentes, separados por pelo menos 21 ADC.';
            campos[3].setCustomValidity(ok?'':erro.textContent);return ok;
        }
        campos.forEach(c=>c.addEventListener('input',validar));
        form.addEventListener('submit',e=>{if(!validar()){e.preventDefault();form.reportValidity();}});validar();
    }
    let consultando = false;
    async function atualizarEstados() {
        if (consultando || document.hidden) return;
        consultando = true;
        try {
            const resposta = await fetch("/sensores/estado", {credentials:"same-origin",cache:"no-store",redirect:"error",headers:{Accept:"application/json"}});
            if (!resposta.ok) throw new Error("consulta indisponível");
            const estados = await resposta.json();
            for (const linha of linhas) {
                const estado = estados[linha.dataset.sensorId];
                if (!estado) continue;
                const comunicacao = linha.querySelector("[data-comunicacao]");
                const instalacao = linha.querySelector("[data-instalacao]");
                const amostra = linha.querySelector("[data-amostra]");
                if (comunicacao) { comunicacao.textContent = estado.comunicacao; comunicacao.classList.add("fg-t-state"); comunicacao.dataset.state = estado.comunicacao === "Online" ? "CONECTADO" : estado.comunicacao === "Aguardando dados" ? "AGUARDANDO_DADOS" : estado.comunicacao === "Sem comunicação" ? "SEM_COMUNICACAO" : ""; }
                if (instalacao) instalacao.textContent = estado.instalacao;
                if (amostra) amostra.textContent = estado.valorBruto == null ? "" :
                    "Última amostra bruta: " + estado.valorBruto + " · " + new Date(estado.ultimaAmostra).toLocaleString("pt-BR") + (estado.faixa ? " · " + ({ATENCAO:"ADC atenção",ELEVADA:"ADC crítico",ADVERTENCIA:"ADC advertência",EMERGENCIA:"ADC emergência",ABAIXO_DO_LIMITE:"ADC normal",NAO_CONFIGURADO:"Sem limites"}[estado.faixa] || "") : "");
                if(amostra) amostra.dataset.faixa=estado.faixa||"";
            }
        } catch (_) {
            for (const linha of linhas) {
                const campo = linha.querySelector("[data-comunicacao]");
                if (campo && campo.textContent === "Online") campo.textContent = "Consulta indisponível";
            }
        } finally { consultando = false; }
    }
    atualizarEstados();
    setInterval(atualizarEstados, 5000);
    document.addEventListener("visibilitychange", atualizarEstados);
});
