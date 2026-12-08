package com.pbe.soda_caustica_flanges.model;
import java.util.List;
public record PainelTelemetriaDTO(List<Dispositivo> sensores,int conectados,int aguardando,int semComunicacao,int flangesMonitoradas,int flangesSemSensor,List<Amostra> historico,List<Evento> eventos,Long selecionado,List<Alerta> alertas) {
    public record Vinculo(Long id,String nome,String localizacao,String unidade){}
    public record Dispositivo(Long id,String codigo,String nome,String modelo,String comunicacao,Integer leitura,String ultimaComunicacao,String faixa,List<Vinculo> flanges,Integer limiteAviso,Integer limiteElevado,Integer limiteAdvertencia,Integer limiteEmergencia){}
    public record Amostra(int valor,String horario){}
    public record Evento(Long id,String tipo,String horario,Integer valor,String motivo){}
    public record Alerta(String chave,String codigo,List<Vinculo> flanges,String gravidade,String situacao,Integer valor,String horario,String descricao,String ultimaComunicacao,Long eventoId,String reconhecidoEm,Integer limiteCritico,Integer valorIdentificacao,Long segundosDecorridos,String modelo,Integer limiteEmergencia,String reconhecidoPor,String ocorrenciaCodigo,Long duracaoTotalSegundos,String silenciadoEm){}
}
