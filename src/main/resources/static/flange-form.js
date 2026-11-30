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
    if (!campo || !situacao) return;
    function atualizar() {
        const selecionado = campo.options[campo.selectedIndex];
        situacao.textContent = selecionado?.dataset.situacao || "";
    }
    campo.addEventListener("change", atualizar);
    atualizar();
});
