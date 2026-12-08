package com.pbe.soda_caustica_flanges.service;
import com.pbe.soda_caustica_flanges.integration.*;
import com.pbe.soda_caustica_flanges.model.ConfiguracaoSerial;
import com.pbe.soda_caustica_flanges.repository.ConfiguracaoSerialRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;
import jakarta.annotation.PreDestroy;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

@Service
@ConditionalOnProperty(name="app.telemetria.serial.enabled",havingValue="true")
public class ConexaoArduinoService implements ApplicationRunner {
    private final PortasArduino portas;
    private final AutorizacaoSerialService autorizacao;
    private final TelemetriaBancadaService telemetria;
    private final ConfiguracaoSerialRepository configs;
    private final ScheduledExecutorService executor=Executors.newScheduledThreadPool(16,r->{Thread t=new Thread(r,"flangeguard-serial");t.setDaemon(true);return t;});
    private final Map<Long,Sessao> sessoes=new LinkedHashMap<>();
    private long proximoId=1;
    private boolean iniciado;
    public record Estado(String estado,String mensagem,String porta,Long sensorId,String codigo,boolean solicitado,boolean automatica,boolean portaAberta,Integer ultimaLeitura,String ultimaLeituraEm,int baud){}
    public record Resumo(long recebendo,long aguardando,long semComunicacao,long desconectados){}
    public ConexaoArduinoService(PortasArduino portas,AutorizacaoSerialService autorizacao,TelemetriaBancadaService telemetria,ConfiguracaoSerialRepository configs){
        this.portas=portas;this.autorizacao=autorizacao;this.telemetria=telemetria;this.configs=configs;
    }
    private final class Sessao {
        final Long configId,sensorId;
        String porta,conta,codigo,estado="DESCONECTADO",mensagem="Conexão salva.";
        boolean solicitado,automatica;
        PortasArduino.Conexao conexao;
        LeitorLinhasAdc parser;
        AutorizacaoSerialService.Permissao permissao;
        ScheduledFuture<?> tarefa;
        long proximaTentativa,abertaEm,ultimaLeituraMillis;
        Integer ultimaLeitura;
        Instant ultimaLeituraEm;
        Sessao(Long configId,Long sensorId,String porta,String conta){this.configId=configId;this.sensorId=sensorId;this.porta=porta;this.conta=conta;}
        synchronized Estado snapshot(){return new Estado(estado,mensagem,porta,sensorId,codigo,solicitado,automatica,conexao!=null,ultimaLeitura,ultimaLeituraEm==null?null:ultimaLeituraEm.toString(),9600);}
        void fechar(){if(conexao!=null){try{conexao.close();}catch(RuntimeException|LinkageError ignored){}conexao=null;}parser=null;}
        void tentarDepois(String motivo){fechar();estado="SEM_COMUNICACAO";mensagem=motivo;proximaTentativa=agoraMillis()+3000;}
        synchronized void ciclo(){
            if(!solicitado)return;
            try{
                long agora=agoraMillis();
                if(conexao==null){
                    if(agora<proximaTentativa)return;
                    if(!autorizacao.administradorAtivo(conta)){solicitado=false;estado="ERRO";mensagem="Autorização revogada.";cancelar();return;}
                    try{conexao=portas.abrir(porta);parser=new LeitorLinhasAdc();abertaEm=agora;ultimaLeituraMillis=0;
                        estado="AGUARDANDO_LEITURA";mensagem="Porta aberta · aguardando primeira leitura.";
                    }catch(RuntimeException|LinkageError e){tentarDepois("Porta ocupada ou indisponível. Confira o cabo e feche o Monitor Serial ou a ponte PowerShell. Nova tentativa em 3 s.");}
                    return;
                }
                byte[] buffer=new byte[1024];int n=conexao.ler(buffer);
                if(n<0){tentarDepois("USB interrompido. Aguardando retorno da mesma porta.");return;}
                if(n>0){
                    var valores=parser.receber(buffer,n);
                    if(!valores.isEmpty()){
                        int valor=valores.getLast();long coletada=agoraMillis();
                        try{
                            if(telemetria.receberSerialLocal(sensorId,conta,permissao.credencial(),valor,UUID.randomUUID().toString(),coletada)){
                                ultimaLeitura=valor;ultimaLeituraEm=Instant.ofEpochMilli(coletada);ultimaLeituraMillis=coletada;
                                estado="RECEBENDO_DADOS";mensagem="Recebendo dados reais.";
                            }
                        }catch(IllegalArgumentException e){solicitado=false;fechar();cancelar();estado="ERRO";mensagem="Sensor ou autorização mudou. Confira o cadastro e conecte novamente.";return;}
                        catch(RuntimeException e){estado="ERRO";mensagem="Não foi possível registrar a amostra no banco. Confira o servidor.";return;}
                    }
                }
                if(agora-(ultimaLeituraMillis==0?abertaEm:ultimaLeituraMillis)>60_000)
                    tentarDepois("Sem leituras válidas há 60 s. Confira firmware e cabo; tentando reconectar.");
            }catch(RuntimeException|LinkageError e){tentarDepois("Comunicação serial indisponível. Confira a porta e as permissões.");}
        }
        void cancelar(){if(tarefa!=null){tarefa.cancel(false);tarefa=null;}}
        synchronized void iniciar(AutorizacaoSerialService.Permissao p,String nome,String email,boolean auto){
            permissao=p;codigo=p.codigo();porta=nome;conta=email;automatica=auto;solicitado=true;
            proximaTentativa=0;estado="CONECTANDO";mensagem="Abrindo porta serial.";
            if(iniciado)tarefa=executor.scheduleWithFixedDelay(this::ciclo,0,100,TimeUnit.MILLISECONDS);
        }
        synchronized void parar(){solicitado=false;automatica=false;cancelar();fechar();estado="DESCONECTADO";mensagem="Porta liberada. Reconexão automática desativada.";}
    }
    @Override public synchronized void run(ApplicationArguments args){
        iniciado=true;
        for(var c:configs.findAll().stream().sorted(Comparator.comparing(ConfiguracaoSerial::getId)).toList()){
            proximoId=Math.max(proximoId,c.getId()+1);
            if(c.getSensorId()==null||c.getPorta()==null||sessoes.containsKey(c.getSensorId()))continue;
            Sessao s=new Sessao(c.getId(),c.getSensorId(),c.getPorta(),c.getConta());sessoes.put(s.sensorId,s);
            s.automatica=c.isAutomatica();
            if(c.isAutomatica()){
                try{
                    if(ocupada(c.getPorta(),s.sensorId)||totalAtivas()>=16)throw new IllegalStateException();
                    s.iniciar(autorizacao.autorizar(c.getConta(),c.getSensorId()),c.getPorta(),c.getConta(),true);
                }catch(RuntimeException e){s.estado="ERRO";s.mensagem="Início automático indisponível. Confira vínculo, porta e autorização.";}
            }
        }
    }
    private long totalAtivas(){return sessoes.values().stream().map(Sessao::snapshot).filter(Estado::solicitado).count();}
    private boolean ocupada(String porta,Long id){return sessoes.values().stream().map(Sessao::snapshot).anyMatch(s->s.solicitado()&&!Objects.equals(s.sensorId(),id)&&porta.equalsIgnoreCase(s.porta()));}
    public synchronized Estado conectar(String email,String selecionada,Long id,boolean auto){
        if(selecionada==null||selecionada.isBlank()||selecionada.length()>128||id==null)throw new IllegalArgumentException("Selecione porta e sensor.");
        Sessao s=sessoes.get(id);
        if(s!=null&&s.snapshot().solicitado()){
            if(selecionada.equalsIgnoreCase(s.snapshot().porta()))return s.snapshot();
            throw new IllegalStateException("Sensor já reservado por outra conexão.");
        }
        if(ocupada(selecionada,id))throw new IllegalStateException("Porta já reservada por outra conexão.");
        if(totalAtivas()>=16)throw new IllegalStateException("Limite de 16 conexões simultâneas.");
        if(portas.listar().stream().noneMatch(p->p.nome().equals(selecionada)))throw new IllegalArgumentException("Porta indisponível.");
        var p=autorizacao.autorizar(email,id);
        if(s==null)s=new Sessao(proximoId++,id,selecionada,email);
        configs.save(new ConfiguracaoSerial(s.configId,id==null?null:selecionada,id,email,auto));
        sessoes.put(id,s);s.iniciar(p,selecionada,email,auto);
        return s.snapshot();
    }
    public synchronized Estado desconectar(Long id){
        Sessao s=sessoes.get(id);if(s==null)throw new IllegalArgumentException("Conexão não encontrada.");
        s.parar();configs.save(new ConfiguracaoSerial(s.configId,s.porta,id,s.conta,false));return s.snapshot();
    }
    public synchronized List<Estado> estados(){return sessoes.values().stream().map(Sessao::snapshot).sorted(Comparator.comparing(Estado::solicitado).reversed().thenComparing(Estado::porta)).toList();}
    public synchronized Resumo resumo(){
        var e=estados();return new Resumo(e.stream().filter(s->s.estado().equals("RECEBENDO_DADOS")).count(),
            e.stream().filter(s->Set.of("CONECTANDO","AGUARDANDO_LEITURA").contains(s.estado())).count(),
            e.stream().filter(s->s.estado().equals("SEM_COMUNICACAO")||s.estado().equals("ERRO")).count(),
            e.stream().filter(s->s.estado().equals("DESCONECTADO")).count());
    }
    public List<PortasArduino.Porta> listar(){return portas.listar();}
    long agoraMillis(){return System.currentTimeMillis();}
    // Testes isolados podem avançar um leitor sem iniciar threads ou abrir portas físicas.
    synchronized void ciclo(Long id){Sessao s=sessoes.get(id);if(s!=null)s.ciclo();}
    @PreDestroy public synchronized void encerrar(){for(Sessao s:sessoes.values())s.parar();executor.shutdownNow();}
}
