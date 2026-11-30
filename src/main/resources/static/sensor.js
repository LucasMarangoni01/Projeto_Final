document.addEventListener("DOMContentLoaded", function () {
    const form = document.getElementById("sensorFormPanel");
    document.getElementById("abrirCadastroSensor")?.addEventListener("click", () => {
        if (!form) return;
        form.hidden = false;
        form.scrollIntoView({block:"start", behavior:"smooth"});
        form.querySelector("#nomeSensor")?.focus({preventScroll:true});
    });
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
    const flange=document.getElementById("flangeId"),status=document.getElementById("status");
    function validar() {
        if (!flange || !status) return;
        flange.required=status.value === "INSTALADO";
        flange.setCustomValidity(flange.required && !flange.value ? "Selecione uma flange ou altere o status cadastral." : "");
    }
    flange?.addEventListener("change",validar);status?.addEventListener("change",validar);validar();
});
