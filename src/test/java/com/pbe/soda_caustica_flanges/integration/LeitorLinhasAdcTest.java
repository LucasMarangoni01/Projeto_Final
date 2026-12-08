package com.pbe.soda_caustica_flanges.integration;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class LeitorLinhasAdcTest{
    private List<Integer> ler(LeitorLinhasAdc p,String s){byte[] b=s.getBytes(StandardCharsets.US_ASCII);return p.receber(b,b.length);}
    @Test void aceitaApenasLinhasCompletas(){
        var p=new LeitorLinhasAdc();assertEquals(List.of(),ler(p,"74\r\n10"));
        assertEquals(List.of(102,0,1023),ler(p,"2\r\n0\n1023\n1024\n-1\n1.5\nfoo\n"));
    }
    @Test void recuperaDepoisDeLinhaLonga(){
        var p=new LeitorLinhasAdc();ler(p,"\n");
        assertEquals(List.of(74),ler(p,"1".repeat(150)+"\n74\n"));
    }
}
