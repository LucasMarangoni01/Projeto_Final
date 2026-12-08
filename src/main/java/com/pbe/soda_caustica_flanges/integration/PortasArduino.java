package com.pbe.soda_caustica_flanges.integration;
import com.fazecast.jSerialComm.SerialPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import java.util.*;

@Component
@ConditionalOnProperty(name="app.telemetria.serial.enabled",havingValue="true")
public class PortasArduino {
    public record Porta(String nome,String descricao){}
    public interface Conexao extends AutoCloseable {
        int ler(byte[] buffer);
        @Override void close();
    }
    public List<Porta> listar(){
        return Arrays.stream(SerialPort.getCommPorts()).map(p->new Porta(p.getSystemPortName(),p.getDescriptivePortName())).sorted(Comparator.comparing(Porta::nome)).toList();
    }
    public Conexao abrir(String nome){
        SerialPort p=Arrays.stream(SerialPort.getCommPorts()).filter(x->x.getSystemPortName().equals(nome)).findFirst().orElseThrow(()->new IllegalStateException("Porta não encontrada."));
        p.setComPortParameters(9600,8,SerialPort.ONE_STOP_BIT,SerialPort.NO_PARITY);
        p.setFlowControl(SerialPort.FLOW_CONTROL_DISABLED);
        p.setComPortTimeouts(SerialPort.TIMEOUT_NONBLOCKING,0,0);
        if(!p.openPort())throw new IllegalStateException("Porta ocupada ou indisponível.");
        try{p.flushIOBuffers();}catch(RuntimeException e){p.closePort();throw e;}
        return new Conexao(){
            public int ler(byte[] buffer){
                if(!p.isOpen())return -1;
                int n=p.bytesAvailable();
                if(n<=0)return n;
                return p.readBytes(buffer,Math.min(n,buffer.length));
            }
            public void close(){p.closePort();}
        };
    }
}
