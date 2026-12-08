package com.pbe.soda_caustica_flanges.model;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name="evento_telemetria", indexes=@Index(name="ix_evento_telemetria_sensor_data",columnList="sensor_id,ocorrido_em"))
public class EventoTelemetria {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="sensor_id",nullable=false) private Sensor sensor;
    @Column(nullable=false,length=40) private String tipo;
    @Column(name="ocorrido_em",nullable=false) private LocalDateTime ocorridoEm;
    @Column(name="valor_bruto") private Integer valorBruto;
    @Column(name="motivo",length=40) private String motivo;
    @Column(name="reconhecido_em") private LocalDateTime reconhecidoEm;
    @Column(name="reconhecido_por",length=200) private String reconhecidoPor;
    @Column(name="ocorrencia_codigo",length=36) private String ocorrenciaCodigo;
    @Column(name="ocorrencia_inicio") private LocalDateTime ocorrenciaInicio;
    @Column(name="duracao_segundos") private Long duracaoSegundos;
    @Column(name="flanges_identificacao",columnDefinition="TEXT") private String flangesIdentificacao;
    @Column(name="silenciado_em") private LocalDateTime silenciadoEm;
    @Column(name="silenciado_por",length=200) private String silenciadoPor;
    protected EventoTelemetria() {}
    public String getOcorrenciaCodigo(){return ocorrenciaCodigo;}
    public LocalDateTime getOcorrenciaInicio(){return ocorrenciaInicio;}
    public Long getDuracaoSegundos(){return duracaoSegundos;}
    public LocalDateTime getSilenciadoEm(){return silenciadoEm;}
    public void registrarSilenciamento(LocalDateTime quando,String por){silenciadoEm=quando;silenciadoPor=por;}

    public String getReconhecidoPor(){return reconhecidoPor;}
    public LocalDateTime getReconhecidoEm(){return reconhecidoEm;}
    public void reconhecer(LocalDateTime quando,String por){
        if(reconhecidoEm==null){reconhecidoEm=quando;reconhecidoPor=por;}
    }
    public EventoTelemetria(Sensor sensor,String tipo,LocalDateTime quando,Integer valor) {
        this(sensor,tipo,quando,valor,null);
    }
    public EventoTelemetria(Sensor sensor,String tipo,LocalDateTime quando,Integer valor,String motivo) {
        this.sensor=sensor; this.tipo=tipo; this.ocorridoEm=quando; this.valorBruto=valor; this.motivo=motivo;
        ocorrenciaCodigo=sensor.getTelemetriaOcorrencia();ocorrenciaInicio=sensor.getTelemetriaOcorrenciaInicio();
        flangesIdentificacao=sensor.getFlangesVinculadas().stream().map(f->f.getId()+":"+f.getNomeFlange()).collect(java.util.stream.Collectors.joining("; "));
        if("FAIXA_ABAIXO_DO_LIMITE".equals(tipo)&&ocorrenciaInicio!=null&&motivo==null)duracaoSegundos=Math.max(0,java.time.Duration.between(ocorrenciaInicio,quando).getSeconds());
    }
    public String getMotivo(){return motivo;}
    public Long getId(){return id;}
    public String getTipo(){return tipo;}
    public LocalDateTime getOcorridoEm(){return ocorridoEm;}
    public Integer getValorBruto(){return valorBruto;}
}
