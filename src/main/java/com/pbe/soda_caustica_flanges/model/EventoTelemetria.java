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
    protected EventoTelemetria() {}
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
    }
    public String getMotivo(){return motivo;}
    public Long getId(){return id;}
    public String getTipo(){return tipo;}
    public LocalDateTime getOcorridoEm(){return ocorridoEm;}
    public Integer getValorBruto(){return valorBruto;}
}
