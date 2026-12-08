package com.pbe.soda_caustica_flanges.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Entity
@Table(
        name = "sensor_monitoramento",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_sensor_codigo_identificacao",
                columnNames = "codigo_identificacao"
        )
)
public class Sensor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "codigo_identificacao", nullable = false, updatable = false, length = 60)
    private String codigoIdentificacao;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 40)
    private TipoSensor tipo;

    @Column(name = "nome_sensor", length = 120)
    private String nomeSensor;

    @Column(name = "tipo_descritivo", length = 120)
    private String tipoDescritivo;

    @Column(name = "arquivado_em")
    private LocalDateTime arquivadoEm;

    @Column(length = 100)
    private String fabricante;

    @Column(length = 100)
    private String modelo;

    @Column(name = "numero_serie", length = 100)
    private String numeroSerie;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "flange_id")
    private Flange flange;

    // A FK original preserva o vínculo primário legado. Associações adicionais são cadastrais.
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "sensor_flange_adicional", joinColumns = @JoinColumn(name = "sensor_id"),
            inverseJoinColumns = @JoinColumn(name = "flange_id"),
            uniqueConstraints = @UniqueConstraint(name = "uk_sensor_flange_adicional", columnNames = {"sensor_id", "flange_id"}))
    private Set<Flange> flangesAdicionais = new LinkedHashSet<>();

    @Column(name = "vinculado_em")
    private LocalDateTime vinculadoEm;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private StatusSensor status = StatusSensor.CADASTRADO;

    @Column(name = "data_instalacao")
    private LocalDate dataInstalacao;

    @Column(name = "ultima_calibracao")
    private LocalDate ultimaCalibracao;

    @Column(name = "proxima_calibracao")
    private LocalDate proximaCalibracao;

    @Column(length = 1000)
    private String observacoes;

    // Limite térmico definido pelo responsável técnico para este ponto monitorado.
    @Column(name = "limite_temperatura_alerta")
    private Double limiteTemperaturaAlerta;

    // Apenas o hash SHA-256 do token de hardware é persistido; o segredo puro é exibido uma única vez.
    @Column(name = "token_hardware_hash", length = 64)
    private String tokenHardwareHash;

    @Column(name = "token_hardware_gerado_em")
    private LocalDateTime tokenHardwareGeradoEm;

    @Column(name = "ultima_amostra_bancada_em")
    private LocalDateTime ultimaAmostraBancadaEm;
    @Column(name = "ultimo_valor_bruto")
    private Integer ultimoValorBruto;
    @Column(name="telemetria_estado",length=30)
    private String telemetriaEstado;
    @Column(name="telemetria_faixa",length=30)
    private String telemetriaFaixa;
    @Column(name="telemetria_limite_aviso")
    private Integer telemetriaLimiteAviso;
    @Column(name="telemetria_limite_elevado")
    private Integer telemetriaLimiteElevado;
    @Column(name="telemetria_limite_advertencia") private Integer telemetriaLimiteAdvertencia;
    @Column(name="telemetria_limite_emergencia") private Integer telemetriaLimiteEmergencia;
    public Integer getTelemetriaLimiteAdvertencia(){return telemetriaLimiteAdvertencia!=null?telemetriaLimiteAdvertencia:FaixasAdc.advertencia(telemetriaLimiteAviso,telemetriaLimiteElevado);}
    public Integer getTelemetriaLimiteEmergencia(){return telemetriaLimiteEmergencia!=null?telemetriaLimiteEmergencia:(java.util.Objects.equals(telemetriaLimiteAviso,350)&&java.util.Objects.equals(telemetriaLimiteElevado,650)?Integer.valueOf(850):FaixasAdc.emergencia(telemetriaLimiteElevado));}
    public void configurarCinco(Integer a,Integer w,Integer c,Integer e){
        FaixasAdc.validarCinco(a,w,c,e);configurarFaixas(a,c);telemetriaLimiteAdvertencia=w;telemetriaLimiteEmergencia=e;
    }
    @Column(name="telemetria_ocorrencia",length=36) private String telemetriaOcorrencia;
    @Column(name="telemetria_ocorrencia_inicio") private LocalDateTime telemetriaOcorrenciaInicio;
    public String getTelemetriaOcorrencia(){return telemetriaOcorrencia;}
    public LocalDateTime getTelemetriaOcorrenciaInicio(){return telemetriaOcorrenciaInicio;}
    public void iniciarOcorrencia(LocalDateTime agora){
        if(telemetriaOcorrencia==null){telemetriaOcorrencia=java.util.UUID.randomUUID().toString();telemetriaOcorrenciaInicio=agora;}
    }
    public void encerrarOcorrencia(){telemetriaOcorrencia=null;telemetriaOcorrenciaInicio=null;}
    public String getTelemetriaEstado(){return telemetriaEstado;}
    public void setTelemetriaEstado(String estado){telemetriaEstado=estado;}
    public String getTelemetriaFaixa(){return telemetriaFaixa;}
    public void setTelemetriaFaixa(String faixa){telemetriaFaixa=faixa;}
    public Integer getTelemetriaLimiteAviso(){return telemetriaLimiteAviso;}
    public Integer getTelemetriaLimiteElevado(){return telemetriaLimiteElevado;}
    public boolean possuiFaixasValidas() {
        return FaixasAdc.validas(telemetriaLimiteAviso, telemetriaLimiteElevado);
    }
    public void configurarFaixas(Integer aviso,Integer elevado){
        FaixasAdc.validar(aviso,elevado);
        telemetriaLimiteAviso=aviso; telemetriaLimiteElevado=elevado;
        telemetriaLimiteAdvertencia=FaixasAdc.advertencia(aviso,elevado);
        telemetriaLimiteEmergencia=FaixasAdc.emergencia(elevado);
        if(aviso==350&&elevado==650)telemetriaLimiteEmergencia=FaixasAdc.EMERGENCIA_PADRAO;
    }
    public void inicializarFaixasAdc() {
        if(isVinculoGerenciavel() && !possuiFaixasValidas())
            configurarFaixas(FaixasAdc.ATENCAO_PADRAO,FaixasAdc.CRITICO_PADRAO);
    }
    public LocalDateTime getUltimaAmostraBancadaEm() { return ultimaAmostraBancadaEm; }
    public Integer getUltimoValorBruto() { return ultimoValorBruto; }
    public void registrarAmostraBancada(int valor, LocalDateTime recebidaEm) {
        ultimoValorBruto = valor;
        ultimaAmostraBancadaEm = recebidaEm;
    }
    public void limparComunicacaoBancada() {
        ultimoValorBruto = null;
        ultimaAmostraBancadaEm = null;
        telemetriaEstado = null;
        telemetriaFaixa = null;
        encerrarOcorrencia();
    }
    public boolean temFlangeAtiva() {
        return getFlangesVinculadas().stream().anyMatch(f -> f.isAtivo()
                && f.getUnidade() != null && f.getUnidade().isAtivo());
    }
    // Instalação cadastral, não comprovação de cobertura física.
    public void ativarCadastro() {
        if (!isVinculoGerenciavel() || isArquivado() || flange == null)
            throw new IllegalArgumentException("Sensor sem associação cadastral válida.");
        if (getStatus() != StatusSensor.CADASTRADO && getStatus() != StatusSensor.INSTALADO)
            throw new IllegalArgumentException("Sensor indisponível para ativação.");
        status = StatusSensor.INSTALADO;
        if (dataInstalacao == null) dataInstalacao = LocalDate.now();
    }

    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em")
    private LocalDateTime atualizadoEm;

    @PrePersist
    public void antesDeCriar() {
        LocalDateTime agora = LocalDateTime.now();
        criadoEm = agora;
        atualizadoEm = agora;
        inicializarFaixasAdc();
    }

    @PreUpdate
    public void antesDeAtualizar() {
        atualizadoEm = LocalDateTime.now();
    }

    public boolean isCalibracaoVencida() {
        return proximaCalibracao != null
                && proximaCalibracao.isBefore(LocalDate.now())
                && getStatus() != StatusSensor.DESATIVADO;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getCodigoIdentificacao() { return codigoIdentificacao; }
    public void setCodigoIdentificacao(String codigoIdentificacao) { this.codigoIdentificacao = codigoIdentificacao; }

    public String getNomeSensor() {
        return nomeSensor == null || nomeSensor.isBlank() ? codigoIdentificacao : nomeSensor;
    }
    public void setNomeSensor(String nomeSensor) { this.nomeSensor = nomeSensor; }
    public String getTipoDescritivo() {
        return tipoDescritivo == null || tipoDescritivo.isBlank()
                ? (tipo == null ? "Não informado" : tipo.getDescricao()) : tipoDescritivo;
    }
    public void setTipoDescritivo(String tipoDescritivo) { this.tipoDescritivo = tipoDescritivo; }
    public LocalDateTime getArquivadoEm() { return arquivadoEm; }
    public boolean isArquivado() { return arquivadoEm != null; }
    public void arquivar() {
        if (flange != null || !flangesAdicionais.isEmpty()) throw new IllegalArgumentException("Desvincule o sensor de todas as flanges antes de excluir.");
        arquivadoEm = LocalDateTime.now();
        status = StatusSensor.DESATIVADO;
        tokenHardwareHash = null;
        tokenHardwareGeradoEm = null;
    }
    public boolean isVinculoGerenciavel() {
        return tipo == TipoSensor.DETECCAO_GAS || tipo == TipoSensor.INVENTARIO_GENERICO;
    }

    public TipoSensor getTipo() { return tipo; }
    public void setTipo(TipoSensor tipo) { this.tipo = tipo; }

    public String getFabricante() { return fabricante; }
    public void setFabricante(String fabricante) { this.fabricante = fabricante; }

    public String getModelo() { return modelo; }
    public void setModelo(String modelo) { this.modelo = modelo; }

    public String getNumeroSerie() { return numeroSerie; }
    public void setNumeroSerie(String numeroSerie) { this.numeroSerie = numeroSerie; }

    public Flange getFlange() { return flange; }
    public void setFlange(Flange flange) { this.flange = flange; }

    public LocalDateTime getVinculadoEm() { return vinculadoEm; }

    public List<Flange> getFlangesVinculadas() {
        List<Flange> resultado = new ArrayList<>();
        if (flange != null) resultado.add(flange);
        if (isVinculoGerenciavel()) resultado.addAll(flangesAdicionais);
        return resultado;
    }

    public boolean pertenceA(Long flangeId) {
        return flangeId != null && getFlangesVinculadas().stream()
                .anyMatch(f -> flangeId.equals(f.getId()));
    }

    public void adicionarFlange(Flange destino) {
        if (!isVinculoGerenciavel() || isArquivado() || destino == null || destino.getId() == null)
            throw new IllegalArgumentException("Vínculo cadastral indisponível.");
        if (!pertenceA(destino.getId())) {
            if (flange == null) alterarVinculo(destino);
            else flangesAdicionais.add(destino);
        }
        ativarCadastro();
    }

    public void removerFlange(Long flangeId) {
        if (!isVinculoGerenciavel() || !pertenceA(flangeId)) return;
        if (flange != null && flangeId.equals(flange.getId())) {
            if (flangesAdicionais.isEmpty()) alterarVinculo(null);
            else {
                Flange novoPrincipal = flangesAdicionais.stream()
                        .min(Comparator.comparing(Flange::getId)).orElseThrow();
                flangesAdicionais.remove(novoPrincipal);
                flange = novoPrincipal;
                vinculadoEm = LocalDateTime.now();
                // O equipamento continua instalado no cadastro; nenhuma leitura é transferida.
            }
        } else flangesAdicionais.removeIf(f -> flangeId.equals(f.getId()));
    }

    /** Alteração cadastral; não instala nem aciona equipamento. */
    public void alterarVinculo(Flange destino) {
        Long anterior = flange == null ? null : flange.getId();
        Long novo = destino == null ? null : destino.getId();
        if (java.util.Objects.equals(anterior, novo)) return;
        flange = destino;
        vinculadoEm = destino == null ? null : LocalDateTime.now();
        if (getStatus() != StatusSensor.DESATIVADO) status = StatusSensor.CADASTRADO;
        dataInstalacao = null;
        tokenHardwareHash = null;
        tokenHardwareGeradoEm = null;
        limparComunicacaoBancada();
    }

    public StatusSensor getStatus() {
        return status == null ? StatusSensor.CADASTRADO : status;
    }
    public void setStatus(StatusSensor status) { this.status = status; }

    public LocalDate getDataInstalacao() { return dataInstalacao; }
    public void setDataInstalacao(LocalDate dataInstalacao) { this.dataInstalacao = dataInstalacao; }

    public LocalDate getUltimaCalibracao() { return ultimaCalibracao; }
    public void setUltimaCalibracao(LocalDate ultimaCalibracao) { this.ultimaCalibracao = ultimaCalibracao; }

    public LocalDate getProximaCalibracao() { return proximaCalibracao; }
    public void setProximaCalibracao(LocalDate proximaCalibracao) { this.proximaCalibracao = proximaCalibracao; }

    public String getObservacoes() { return observacoes; }
    public void setObservacoes(String observacoes) { this.observacoes = observacoes; }

    public Double getLimiteTemperaturaAlerta() { return limiteTemperaturaAlerta; }
    public void setLimiteTemperaturaAlerta(Double limiteTemperaturaAlerta) {
        this.limiteTemperaturaAlerta = limiteTemperaturaAlerta;
    }

    public String getTokenHardwareHash() { return tokenHardwareHash; }
    public void setTokenHardwareHash(String tokenHardwareHash) { this.tokenHardwareHash = tokenHardwareHash; }

    public LocalDateTime getTokenHardwareGeradoEm() { return tokenHardwareGeradoEm; }
    public void setTokenHardwareGeradoEm(LocalDateTime tokenHardwareGeradoEm) { this.tokenHardwareGeradoEm = tokenHardwareGeradoEm; }

    public LocalDateTime getCriadoEm() { return criadoEm; }
    public LocalDateTime getAtualizadoEm() { return atualizadoEm; }
}
