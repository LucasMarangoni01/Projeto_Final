package com.pbe.soda_caustica_flanges.model;
import jakarta.persistence.*;

@Entity
@Table(name="configuracao_serial_local")
public class ConfiguracaoSerial {
    @Id private Long id=1L;
    @Column(length=128) private String porta;
    private Long sensorId;
    @Column(length=200) private String conta;
    private boolean automatica;
    protected ConfiguracaoSerial(){}
    public ConfiguracaoSerial(String porta,Long sensorId,String conta,boolean automatica){
        this.porta=porta;this.sensorId=sensorId;this.conta=conta;this.automatica=automatica;
    }
    public ConfiguracaoSerial(Long id,String porta,Long sensorId,String conta,boolean automatica){
        this(porta,sensorId,conta,automatica);this.id=id;
    }
    public Long getId(){return id;}
    public String getPorta(){return porta;}
    public Long getSensorId(){return sensorId;}
    public String getConta(){return conta;}
    public boolean isAutomatica(){return automatica;}
}
