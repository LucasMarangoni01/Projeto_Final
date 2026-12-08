package com.pbe.soda_caustica_flanges.service;

import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.Objects;

@Service
public class EstadoTelemetriaService {
    public static final int PRAZO_SEGUNDOS=60;
    private final SensorRepository sensores;
    private final EventoTelemetriaRepository eventos;
    public EstadoTelemetriaService(SensorRepository sensores,EventoTelemetriaRepository eventos){
        this.sensores=sensores;this.eventos=eventos;
    }
    public static String comunicacao(Sensor s,LocalDateTime agora){
        if(s.getStatus()!=StatusSensor.INSTALADO || s.getUltimaAmostraBancadaEm()==null || s.getUltimoValorBruto()==null)
            return "AGUARDANDO_DADOS";
        return s.getUltimaAmostraBancadaEm().isBefore(agora.minusSeconds(PRAZO_SEGUNDOS))
                || s.getUltimaAmostraBancadaEm().isAfter(agora.plusSeconds(5)) ? "SEM_COMUNICACAO" : "CONECTADO";
    }
    // Faixas de contagens ADC apenas para demonstração, sem inferência de gás ou segurança.
    public static String faixa(String anterior,Integer aviso,Integer elevado,int valor){
        if(!FaixasAdc.validas(aviso,elevado))return "NAO_CONFIGURADO";
        if(valor>=elevado || ("ELEVADA".equals(anterior)&&valor>=elevado-FaixasAdc.HISTERESE))return "ELEVADA";
        if(valor>=aviso || ((FaixasAdc.nivel(anterior)>0)&&valor>=aviso-FaixasAdc.HISTERESE))return "ATENCAO";
        return "ABAIXO_DO_LIMITE";
    }
    public static String faixaCinco(String anterior,Sensor s,int valor){
        if(!s.possuiFaixasValidas())return "NAO_CONFIGURADO";
        Integer[] limites={s.getTelemetriaLimiteAviso(),s.getTelemetriaLimiteAdvertencia(),s.getTelemetriaLimiteElevado(),s.getTelemetriaLimiteEmergencia()};
        int antigo=FaixasAdc.nivel(anterior);
        for(int i=3;i>=0;i--)if(limites[i]!=null&&(valor>=limites[i]||(antigo>=i+1&&valor>=limites[i]-FaixasAdc.HISTERESE)))return FaixasAdc.nome(i+1);
        return "ABAIXO_DO_LIMITE";
    }
    // Chamado dentro da transação que mantém lock do sensor.
    public void registrar(Sensor s,int valor,LocalDateTime agora){
        s.inicializarFaixasAdc();
        String anterior=comunicacao(s,agora);
        if("SEM_COMUNICACAO".equals(anterior) && !"SEM_COMUNICACAO".equals(s.getTelemetriaEstado()))
            registrarEvento(s,"COMUNICACAO_INTERROMPIDA",agora,null);
        if(!"CONECTADO".equals(s.getTelemetriaEstado()) || !"CONECTADO".equals(anterior))
            registrarEvento(s,"SEM_COMUNICACAO".equals(anterior)?"COMUNICACAO_RESTABELECIDA":"COMUNICACAO_INICIADA",agora,valor);
        s.setTelemetriaEstado("CONECTADO");
        String antiga=s.getTelemetriaFaixa();
        String nova=faixaCinco("CONECTADO".equals(anterior)?antiga:null,s,valor);
        if((!Objects.equals(antiga,nova) || (FaixasAdc.nivel(nova)>0 && (s.getTelemetriaOcorrencia()==null || !"CONECTADO".equals(anterior))) || (FaixasAdc.nivel(nova)==0 && s.getTelemetriaOcorrencia()!=null)) && !"NAO_CONFIGURADO".equals(nova)
                && (!"ABAIXO_DO_LIMITE".equals(nova)||FaixasAdc.nivel(antiga)>0||s.getTelemetriaOcorrencia()!=null))
            registrarFaixa(s,nova,agora,valor,null);
        s.setTelemetriaFaixa(nova);
    }
    private void registrarFaixa(Sensor s,String nova,LocalDateTime agora,int valor,String motivo){
        if(FaixasAdc.nivel(nova)>0)s.iniciarOcorrencia(agora);
        eventos.save(new EventoTelemetria(s,"FAIXA_"+nova,agora,valor,motivo));
        if(FaixasAdc.nivel(nova)==0&&motivo==null)s.encerrarOcorrencia();
    }
    private void registrarEvento(Sensor s,String tipo,LocalDateTime agora,Integer valor){
        eventos.save(new EventoTelemetria(s,tipo,agora,valor));
    }
    @Transactional
    public void verificarPerdas(){
        LocalDateTime agora=LocalDateTime.now();
        for(Long id:sensores.candidatosTelemetriaExpirada(agora.minusSeconds(PRAZO_SEGUNDOS))){
            Sensor s=sensores.findParaAlterar(id).orElse(null);
            if(s==null || s.isArquivado() || !s.isVinculoGerenciavel() || s.getStatus()!=StatusSensor.INSTALADO
                    || !s.temFlangeAtiva() || !"SEM_COMUNICACAO".equals(comunicacao(s,agora))
                    || "SEM_COMUNICACAO".equals(s.getTelemetriaEstado())) continue;
            s.setTelemetriaEstado("SEM_COMUNICACAO");
            registrarEvento(s,"COMUNICACAO_INTERROMPIDA",agora,null);
        }
    }
    @Transactional
    public void configurar(Long id,Integer aviso,Integer elevado){
        FaixasAdc.validar(aviso,elevado);
        Sensor s=sensores.findParaAlterar(id).orElseThrow(()->new IllegalArgumentException("Sensor não encontrado."));
        if(s.isArquivado()||!s.isVinculoGerenciavel())throw new IllegalArgumentException("Sensor indisponível.");
        aplicarConfiguracao(s,aviso,elevado,LocalDateTime.now(),"CONFIGURACAO");
    }
    @Transactional
    public void configurarCinco(Long id,Integer a,Integer w,Integer c,Integer e){
        FaixasAdc.validarCinco(a,w,c,e);
        Sensor s=sensores.findParaAlterar(id).orElseThrow(()->new IllegalArgumentException("Sensor não encontrado."));
        if(s.isArquivado()||!s.isVinculoGerenciavel())throw new IllegalArgumentException("Sensor indisponível.");
        String anterior=s.getTelemetriaFaixa();
        s.configurarCinco(a,w,c,e);
        reclassificar(s,anterior,LocalDateTime.now(),"CONFIGURACAO");
    }
    @Transactional
    public void restaurar(Long id){
        configurarCinco(id,350,500,650,850);
    }
    @Transactional
    public void inicializarPadroes(){
        var tipos=java.util.List.of(TipoSensor.DETECCAO_GAS,TipoSensor.INVENTARIO_GENERICO);
        LocalDateTime agora=LocalDateTime.now();
        for(Long id:sensores.idsSemFaixasValidas(tipos)){
            Sensor s=sensores.findParaAlterar(id).orElse(null);
            if(s!=null && !s.isArquivado() && s.isVinculoGerenciavel() && !s.possuiFaixasValidas())
                aplicarConfiguracao(s,FaixasAdc.ATENCAO_PADRAO,FaixasAdc.CRITICO_PADRAO,agora,"PADRAO_INICIAL");
        }
    }
    private void aplicarConfiguracao(Sensor s,int aviso,int elevado,LocalDateTime agora,String motivo){
        if(Objects.equals(s.getTelemetriaLimiteAviso(),aviso)&&Objects.equals(s.getTelemetriaLimiteElevado(),elevado))return;
        String anterior=s.getTelemetriaFaixa();
        s.configurarFaixas(aviso,elevado);
        reclassificar(s,anterior,agora,motivo);
    }
    private void reclassificar(Sensor s,String anterior,LocalDateTime agora,String motivo){
        // A configuração não é uma amostra: não cria leituras nem altera o horário de comunicação.
        if(!"CONECTADO".equals(comunicacao(s,agora)) || s.getUltimoValorBruto()<FaixasAdc.MINIMO
                || s.getUltimoValorBruto()>FaixasAdc.MAXIMO){
            s.setTelemetriaFaixa(null);
            return;
        }
        String nova=faixaCinco(null,s,s.getUltimoValorBruto());
        if((!Objects.equals(anterior,nova) || (FaixasAdc.nivel(nova)>0&&s.getTelemetriaOcorrencia()==null)) &&
                (!"ABAIXO_DO_LIMITE".equals(nova)||FaixasAdc.nivel(anterior)>0||s.getTelemetriaOcorrencia()!=null)){
            registrarFaixa(s,nova,agora,s.getUltimoValorBruto(),motivo);
        }
        s.setTelemetriaFaixa(nova);
    }
}
