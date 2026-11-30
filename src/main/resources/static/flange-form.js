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
    if (!campo || !situacao || !confirmar) return;
    function atualizar() {
        const selecionado = campo.options[campo.selectedIndex];
        const selecionavel = !!campo.value && campo.value !== "manter";
        confirmar.disabled = !selecionavel || selecionado?.dataset.instalado === "true";
        if (confirmar.disabled) confirmar.checked = false;
        situacao.textContent = selecionavel ? (selecionado?.dataset.situacao || "") : "";
    }
    campo.addEventListener("change", () => { confirmar.checked = false; atualizar(); });
    atualizar();
});
