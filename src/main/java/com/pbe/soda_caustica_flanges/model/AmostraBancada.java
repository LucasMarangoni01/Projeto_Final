package com.pbe.soda_caustica_flanges.model;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name="amostra_bancada", uniqueConstraints=@UniqueConstraint(name="uk_amostra_bancada_sensor_msg",columnNames={"sensor_id","codigo_mensagem"}))
public class AmostraBancada {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="sensor_id",nullable=false)
    private Sensor sensor;
    @Column(name="codigo_mensagem",nullable=false,length=80)
    private String codigoMensagem;
    @Column(name="valor_bruto",nullable=false)
    private int valorBruto;
    @Column(name="coletada_epoch_ms",nullable=false)
    private long coletadaEmEpochMs;
    @Column(name="recebida_em",nullable=false)
    private LocalDateTime recebidaEm;
    public int getValorBruto(){return valorBruto;}
    public LocalDateTime getRecebidaEm(){return recebidaEm;}
    protected AmostraBancada() {}
    public AmostraBancada(Sensor sensor, String codigo, int valor, long coletada, LocalDateTime recebida) {
        this.sensor=sensor; this.codigoMensagem=codigo; this.valorBruto=valor;
        this.coletadaEmEpochMs=coletada; this.recebidaEm=recebida;
    }
}
