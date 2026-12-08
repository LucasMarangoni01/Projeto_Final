package com.pbe.soda_caustica_flanges.service;
import com.pbe.soda_caustica_flanges.integration.*;
import com.pbe.soda_caustica_flanges.model.ConfiguracaoSerial;
import com.pbe.soda_caustica_flanges.repository.ConfiguracaoSerialRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;
import jakarta.annotation.PreDestroy;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

@Service
@ConditionalOnProperty(name="app.telemetria.serial.enabled",havingValue="true")
public class ConexaoArduinoService implements ApplicationRunner {
    private final PortasArduino portas;
    private final AutorizacaoSerialService autorizacao;
    private final TelemetriaBancadaService telemetria;
    private final ConfiguracaoSerialRepository configs;
    private final ScheduledExecutorService executor=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"flangeguard-serial");t.setDaemon(true);return t;});
    private PortasArduino.Conexao conexao;
    private LeitorLinhasAdc parser;
    private AutorizacaoSerialService.Permissao permissao;
    private String porta,conta,estado="DESCONECTADO",mensagem="Selecione uma porta e um sensor.";
    private Long sensorId;
    private boolean solicitado,automatica;
    private long proximaTentativa,abertaEm,ultimaLeituraMillis;
    private Integer ultimaLeitura;
    private Instant ultimaLeituraEm;
    public record Estado(String estado,String mensagem,String porta,Long sensorId,boolean solicitado,boolean automatica,boolean portaAberta,Integer ultimaLeitura,String ultimaLeituraEm,int baud){}
    public ConexaoArduinoService(PortasArduino portas,AutorizacaoSerialService autorizacao,TelemetriaBancadaService telemetria,ConfiguracaoSerialRepository configs){
        this.portas=portas;this.autorizacao=autorizacao;this.telemetria=telemetria;this.configs=configs;
    }
    @Override public synchronized void run(ApplicationArguments args){
        configs.findById(1L).ifPresent(c->{
            porta=c.getPorta();sensorId=c.getSensorId();conta=c.getConta();automatica=c.isAutomatica();
            if(automatica&&porta!=null&&sensorId!=null){
                try{permissao=autorizacao.autorizar(conta,sensorId);solicitado=true;estado="CONECTANDO";mensagem="Conexão automática solicitada.";}
                catch(RuntimeException e){estado="ERRO";mensagem="Conexão automática não autorizada. Selecione um sensor e conecte novamente.";}
            }
        });
        executor.scheduleWithFixedDelay(this::ciclo,0,100,TimeUnit.MILLISECONDS);
    }
    public synchronized Estado conectar(String email,String selecionada,Long id,boolean auto){
        if(selecionada==null||selecionada.isBlank()||selecionada.length()>128||id==null)throw new IllegalArgumentException("Selecione porta e sensor.");
        if(solicitado){
            if(Objects.equals(porta,selecionada)&&Objects.equals(sensorId,id))return estado();
            throw new IllegalStateException("Desconecte a sessão atual antes de trocar porta ou sensor.");
        }
        if(portas.listar().stream().noneMatch(p->p.nome().equals(selecionada)))throw new IllegalArgumentException("Porta indisponível. Detecte os dispositivos novamente.");
        var p=autorizacao.autorizar(email,id);
        configs.save(new ConfiguracaoSerial(selecionada,id,email,auto));
        porta=selecionada;sensorId=id;conta=email;permissao=p;automatica=auto;solicitado=true;
        ultimaLeitura=null;ultimaLeituraEm=null;ultimaLeituraMillis=0;proximaTentativa=0;
        estado="CONECTANDO";mensagem="Abrindo porta serial.";
        return estado();
    }
    public synchronized Estado desconectar(){
        solicitado=false;automatica=false;fechar();
        estado="DESCONECTADO";mensagem="Porta liberada. Reconexão automática desativada.";
        configs.save(new ConfiguracaoSerial(porta,sensorId,conta,false));
        return estado();
    }
    public synchronized Estado estado(){
        return new Estado(estado,mensagem,porta,sensorId,solicitado,automatica,conexao!=null,ultimaLeitura,ultimaLeituraEm==null?null:ultimaLeituraEm.toString(),9600);
    }
    public List<PortasArduino.Porta> listar(){return portas.listar();}
    private void fechar(){if(conexao!=null){try{conexao.close();}catch(RuntimeException|LinkageError ignored){}conexao=null;}parser=null;}
    long agoraMillis(){return System.currentTimeMillis();}
    private void tentarDepois(String motivo){
        fechar();estado="SEM_COMUNICACAO";mensagem=motivo;proximaTentativa=agoraMillis()+3000;
    }
    synchronized void ciclo(){
        if(!solicitado)return;
        try{
            long agora=agoraMillis();
            if(conexao==null){
                if(agora<proximaTentativa)return;
                if(!autorizacao.administradorAtivo(conta)){solicitado=false;estado="ERRO";mensagem="Autorização revogada.";return;}
                try{conexao=portas.abrir(porta);parser=new LeitorLinhasAdc();abertaEm=agora;ultimaLeituraMillis=0;
                    estado="AGUARDANDO_LEITURA";mensagem="Porta aberta · aguardando leitura.";
                }catch(RuntimeException|LinkageError e){tentarDepois("Porta indisponível. Confira o cabo e feche o Monitor Serial ou a ponte PowerShell. Nova tentativa em 3 s.");}
                return;
            }
            byte[] buffer=new byte[1024];int n=conexao.ler(buffer);
            if(n<0){tentarDepois("Conexão USB interrompida. Aguardando retorno da mesma porta.");return;}
            if(n>0){
                var valores=parser.receber(buffer,n);
                // Igual à ponte: só a leitura completa mais recente do lote.
                if(!valores.isEmpty()){
                    int valor=valores.getLast();long coletada=agoraMillis();
                    try{
                        if(telemetria.receberSerialLocal(sensorId,conta,permissao.credencial(),valor,UUID.randomUUID().toString(),coletada)){
                            ultimaLeitura=valor;ultimaLeituraEm=Instant.ofEpochMilli(coletada);ultimaLeituraMillis=coletada;
                            estado="RECEBENDO_DADOS";mensagem="Recebendo dados reais.";
                        }
                    }catch(IllegalArgumentException e){solicitado=false;fechar();estado="ERRO";mensagem="Sensor ou autorização mudou. Confira o cadastro e conecte novamente.";return;}
                    catch(RuntimeException e){estado="ERRO";mensagem="Banco de dados indisponível. Nenhuma amostra fictícia será criada.";return;}
                }
            }
            if(agora-(ultimaLeituraMillis==0?abertaEm:ultimaLeituraMillis)>60_000)
                tentarDepois("Sem leituras válidas há 60 s. Confira o firmware e o cabo; tentando reconectar.");
        }catch(RuntimeException|LinkageError e){tentarDepois("Comunicação serial indisponível. Confira a porta e a permissão do computador.");}
    }
    @PreDestroy public synchronized void encerrar(){solicitado=false;fechar();executor.shutdownNow();}
}
