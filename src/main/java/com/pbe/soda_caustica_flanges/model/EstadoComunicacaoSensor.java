package com.pbe.soda_caustica_flanges.model;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Diagnóstico de disponibilidade de dados, nunca diagnóstico físico de vazamento.
 * Usa a última leitura do SENSOR instalado (não a última leitura de outra
 * instrumentação que tenha compartilhado a mesma flange).
 */
public record EstadoComunicacaoSensor(String codigo, String rotulo,
                                      String mensagem, int prioridade, String monitoramento) {

    public EstadoComunicacaoSensor(String codigo, String rotulo, String mensagem, int prioridade) {
        this(codigo, rotulo, mensagem, prioridade, "Não avaliado");
    }

    /** Validação das leituras térmicas legadas. As amostras de bancada usam registro separado.
     * Registros de origem não verificada ou exercícios permanecem no histórico. */
    public static boolean leituraValida(Sensor sensor, LeituraSensor leitura) {
        if (sensor == null || leitura == null || sensor.getTipo() != TipoSensor.TEMPERATURA_SUPERFICIE
                || !"MQTT".equals(leitura.getOrigem()) || leitura.getRecebidaEm() == null
                || leitura.getSensor() == null || !Objects.equals(sensor.getId(), leitura.getSensor().getId())
                || leitura.getTemperatura() == null || !Double.isFinite(leitura.getTemperatura())
                || leitura.getTemperatura() < -100.0 || leitura.getTemperatura() > 400.0) return false;
        return (sensor.getFlange() == null || (leitura.getFlange() != null
                && Objects.equals(sensor.getFlange().getId(), leitura.getFlange().getId())))
                && (sensor.getVinculadoEm() == null || !leitura.getRecebidaEm().isBefore(sensor.getVinculadoEm()));
    }

    public static String integracao(Sensor sensor) {
        return sensor.getTipo() == TipoSensor.TEMPERATURA_SUPERFICIE
                ? "Perfil térmico legado"
                : "Leitura bruta de protótipo; não comprova detecção de vazamento";
    }

    /** Rótulo compacto de comunicação; não é uma confirmação de segurança física. */
    public String getComunicacao() {
        return switch (codigo) {
            case "LEITURA_RECENTE" -> "Online";
            case "AGUARDANDO_DADOS" -> "Aguardando dados";
            case "INTEGRACAO_PENDENTE", "LEITURA_DESATUALIZADA", "NAO_INSTALADO" -> "Sem comunicação";
            case "SEM_SENSOR" -> "Sem sensor";
            default -> "Não confirmada";
        };
    }

    public static String rotuloInstalacao(Sensor sensor) {
        if (sensor.isVinculoGerenciavel() && sensor.getFlange() != null && (sensor.getStatus() == StatusSensor.INSTALADO || sensor.getStatus() == StatusSensor.CADASTRADO)) return "Instalado / Ativo";
        return sensor.getStatus().getDescricao();
    }

    public static EstadoComunicacaoSensor avaliar(
            List<Sensor> sensores, Map<Long, LeituraSensor> ultimasPorSensor,
            LocalDateTime agora, long intervaloMinutos) {
        Objects.requireNonNull(sensores, "sensores");
        Objects.requireNonNull(ultimasPorSensor, "ultimasPorSensor");
        Objects.requireNonNull(agora, "agora");

        if (sensores.isEmpty()) {
            return new EstadoComunicacaoSensor(
                    "SEM_SENSOR", "SEM SENSOR",
                    "Nenhum sensor vinculado. Sem monitoramento automático; o status cadastral não comprova segurança.",
                    10);
        }

        List<Sensor> instalados = sensores.stream()
                .filter(s -> s.getStatus() == StatusSensor.INSTALADO)
                .toList();

        if (instalados.isEmpty()) {
            return new EstadoComunicacaoSensor(
                    "NAO_INSTALADO", "SEM COMUNICAÇÃO",
                    "Há sensor cadastrado, mas nenhum marcado como instalado. "
                            + "O cadastro não confirma conexão física nem comunicação.",
                    15);
        }

        long prazo = Math.max(1, intervaloMinutos);
        LocalDateTime limite = agora.minusMinutes(prazo);
        int semPrimeiraLeitura = 0;
        int semAtualizacao = 0;
        int semIntegracao = 0;
        boolean todosAvaliados = instalados.size() == sensores.size();
        boolean limiteUltrapassado = false;
        int gravidadeAdc = 0;
        boolean temAdc = false;

        for (Sensor sensor : instalados) {
            if (sensor.isVinculoGerenciavel()) {
                temAdc = true;
                LocalDateTime amostra = sensor.getUltimaAmostraBancadaEm();
                if (amostra == null || sensor.getUltimoValorBruto() == null) semPrimeiraLeitura++;
                else if (amostra.isBefore(agora.minusSeconds(60)) || amostra.isAfter(agora.plusSeconds(5))) semAtualizacao++;
                else {
                    String faixa = sensor.getTelemetriaFaixa();
                    if (FaixasAdc.nivel(faixa)>0) gravidadeAdc=Math.max(gravidadeAdc,FaixasAdc.nivel(faixa));
                    else if (!"ABAIXO_DO_LIMITE".equals(faixa)) todosAvaliados = false;
                }
                continue;
            }
            if (sensor.getTipo() != TipoSensor.TEMPERATURA_SUPERFICIE) {
                semIntegracao++;
                continue;
            }
            LeituraSensor ultima = ultimasPorSensor.get(sensor.getId());
            if (!leituraValida(sensor, ultima)) {
                semPrimeiraLeitura++;
            } else if (ultima.getRecebidaEm().isBefore(limite)
                    || ultima.getRecebidaEm().isAfter(agora.plusMinutes(1))) {
                semAtualizacao++;
            } else {
                Double limiteTermico = sensor.getLimiteTemperaturaAlerta();
                if (limiteTermico == null || !Double.isFinite(limiteTermico)) todosAvaliados = false;
                else if (ultima.getTemperatura() >= limiteTermico) limiteUltrapassado = true;
            }
        }

        // Um alerta ADC recente de outro sensor da mesma área não é ocultado
        // por uma falha de comunicação. O inventário informa cada comunicação.
        if (gravidadeAdc > 0) {
            return new EstadoComunicacaoSensor("LEITURA_RECENTE", "ONLINE",
                    "Faixa ADC observada na área vinculada; não identifica vazamento ou flange de origem.",
                    switch(gravidadeAdc){case 4->80;case 3->70;case 2->60;default->45;}, switch(gravidadeAdc){case 4->"ADC_EMERGENCIA";case 3->"ADC_CRITICO";case 2->"ADC_ADVERTENCIA";default->"ADC_ATENCAO";});
        }
        // Precedência: um dispositivo com histórico desatualizado não deve
        // aparecer como se nunca tivesse transmitido.
        if (semAtualizacao > 0) {
            return new EstadoComunicacaoSensor(
                    "LEITURA_DESATUALIZADA", "SEM COMUNICAÇÃO",
                    semAtualizacao + " sensor(es) instalado(s) já enviaram leituras, "
                            + "mas não há leitura válida dentro do prazo de comunicação. Possível interrupção: verifique a comunicação; "
                            + "isso não comprova defeito nem vazamento.",
                    55);
        }

        if (semPrimeiraLeitura > 0) {
            return new EstadoComunicacaoSensor(
                    "AGUARDANDO_DADOS", "AGUARDANDO DADOS",
                    semPrimeiraLeitura + " sensor(es) marcado(s) como instalado(s) "
                            + "ainda não enviaram a primeira leitura. A integração do "
                            + "hardware não comprova comunicação.",
                    25);
        }

        if (semIntegracao > 0) {
            return new EstadoComunicacaoSensor("INTEGRACAO_PENDENTE", "SEM COMUNICAÇÃO",
                    semIntegracao + " sensor(es) sem perfil de comunicação habilitado. Instalação cadastrada não comprova transmissão de dados.", 25);
        }

        return new EstadoComunicacaoSensor(
                "LEITURA_RECENTE", "ONLINE",
                "Há leitura válida recente; isso não confirma segurança operacional.",
                0, limiteUltrapassado ? "Alerta" : todosAvaliados ? (temAdc ? "ADC_NORMAL" : "Normal") : "Não avaliado");
    }
}
