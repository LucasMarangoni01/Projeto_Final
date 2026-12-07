package com.pbe.soda_caustica_flanges.model;
import java.util.List;
public record PainelTelemetriaDTO(List<Dispositivo> sensores,int conectados,int aguardando,int semComunicacao,int flangesMonitoradas,int flangesSemSensor,List<Amostra> historico,List<Evento> eventos,Long selecionado) {
    public record Vinculo(Long id,String nome){}
    public record Dispositivo(Long id,String codigo,String nome,String modelo,String comunicacao,Integer leitura,String ultimaComunicacao,String faixa,List<Vinculo> flanges){}
    public record Amostra(int valor,String horario){}
    public record Evento(Long id,String tipo,String horario,Integer valor){}
}
