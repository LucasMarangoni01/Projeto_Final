document.addEventListener("DOMContentLoaded", () => {
    const unidadeSelect = document.getElementById("unidadeId");
    const localizacaoInput = document.getElementById("localizacao");

    if (!localizacaoInput || !unidadeSelect) {
        return;
    }

    const preencherLocalizacao = () => {
        const opcaoSelecionada = unidadeSelect.selectedOptions[0];

        if (!opcaoSelecionada || !unidadeSelect.value) {
            localizacaoInput.value = "";
            return;
        }

        localizacaoInput.value = opcaoSelecionada.dataset.localizacao || "";
    };

    unidadeSelect.addEventListener("change", preencherLocalizacao);
    preencherLocalizacao();
});

document.addEventListener("DOMContentLoaded", function () {
    const campo = document.getElementById("sensorGasId");
    const situacao = document.getElementById("sensorGasSituacao");
    const confirmar = document.getElementById("confirmarInstalacao");
    const disponibilidade = document.getElementById("sensorGasDisponibilidade");
    const consulta = document.getElementById("sensorGasConsulta");
    if (!campo || !situacao || !confirmar) return;

    let consultando = false;
    // Não substitui a escolha de um administrador nem desvincula silenciosamente.
    let escolha = campo.value;
    let confirmacaoEditada = false;
    let assinaturaInicial = null;
    let vinculosMudaram = false;
    let ultimaResposta = null;
    function atualizar() {
        const selecionado = campo.selectedOptions[0];
        const valido = !!selecionado && !selecionado.disabled;
        confirmar.disabled = !valido || selecionado.dataset.confirmavel !== "true";
        if (confirmar.disabled) confirmar.checked = false;
        else if (!confirmacaoEditada && selecionado.dataset.instalado === "true") confirmar.checked = true;
        situacao.textContent = escolha ? (selecionado?.dataset.situacao || "") : "";
        campo.setCustomValidity(vinculosMudaram
            ? "O vínculo desta flange mudou em outra sessão. Recarregue o formulário antes de salvar."
            : !valido ? "O sensor selecionado não está disponível. Escolha outro ou nenhum." : "");
    }

    function aplicar(opcoes) {
        const atuais = opcoes.filter(s => s.vinculado).map(s=>String(s.id)).sort();
        const assinatura = atuais.join(",");
        if (assinaturaInicial === null) assinaturaInicial = assinatura;
        else if (assinaturaInicial !== assinatura) vinculosMudaram = true;
        const anterior = confirmar.checked;
        const frag = document.createDocumentFragment();
        const sem = new Option("Nenhum sensor vinculado", "");
        frag.append(sem);
        if (atuais.length > 1) frag.append(new Option("Manter vínculos anteriores","manter"));
        for (const sensor of opcoes) {
            const opt = new Option(sensor.rotulo, String(sensor.id));
            opt.disabled = !sensor.selecionavel;
            opt.dataset.situacao = sensor.situacao;
            opt.dataset.confirmavel = String(sensor.confirmavel);
            opt.dataset.instalado = String(sensor.instalado);
            frag.append(opt);
        }
        if (escolha && !Array.from(frag.children).some(opt=>opt.value===escolha)) {
            const removido = new Option("Sensor não disponível nesta consulta", escolha);
            removido.disabled = true;
            removido.dataset.situacao = "O sensor foi excluído ou não está mais disponível.";
            frag.append(removido);
        }
        campo.replaceChildren(frag);
        campo.value = escolha;
        confirmar.checked = anterior;
        disponibilidade.textContent = opcoes.some(s=>s.selecionavel) ? "" :
            "Nenhum sensor selecionável. Os indisponíveis estão identificados na lista.";
        atualizar();
    }

    campo.addEventListener("change", () => {
        escolha = campo.value;
        confirmacaoEditada = false;
        confirmar.checked = false;
        atualizar();
    });
    confirmar.addEventListener("change", () => { confirmacaoEditada = true; });
    campo.form?.addEventListener("submit", e => {
        atualizar();
        if (!campo.checkValidity()) { e.preventDefault(); campo.reportValidity(); }
    });
    // A assinatura do vínculo original é fornecida pelo HTML, inclusive antes da primeira consulta.
    assinaturaInicial = Array.from(campo.options)
        .filter(o => o.dataset.vinculado === "true").map(o=>o.value).sort().join(",");
    async function consultar() {
        if (consultando || document.hidden || !campo.dataset.url) return;
        consultando = true;
        try {
            const url = new URL(campo.dataset.url, location.origin);
            if (campo.dataset.flangeId) url.searchParams.set("flangeId",campo.dataset.flangeId);
            const resposta = await fetch(url,{credentials:"same-origin",cache:"no-store",
                redirect:"error",headers:{Accept:"application/json"}});
            if (!resposta.ok) throw new Error("Consulta indisponível");
            const dados = await resposta.json();
            if (!Array.isArray(dados)) throw new Error("Resposta inválida");
            const chave = JSON.stringify(dados);
            if (chave !== ultimaResposta) { aplicar(dados); ultimaResposta=chave; }
            consulta.textContent = vinculosMudaram ? "Vínculo alterado em outra sessão. Recarregue antes de salvar." : "";
        } catch (_) {
            consulta.textContent = "Não foi possível atualizar a disponibilidade. Última lista mantida.";
        } finally {consultando=false;}
    }
    atualizar();
    consultar();
    setInterval(consultar,7000);
    document.addEventListener("visibilitychange",()=>{if(!document.hidden)consultar();});
});
