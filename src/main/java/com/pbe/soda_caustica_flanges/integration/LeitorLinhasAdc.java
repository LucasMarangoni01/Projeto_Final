package com.pbe.soda_caustica_flanges.integration;
import java.util.ArrayList;
import java.util.List;

/** Parser incremental de Serial.println: aceita somente linhas ASCII completas 0..1023. */
public final class LeitorLinhasAdc {
    private final StringBuilder linha=new StringBuilder();
    private boolean descartar=true;
    public List<Integer> receber(byte[] dados,int n){
        List<Integer> valores=new ArrayList<>();
        for(int i=0;i<n;i++){
            int c=dados[i]&255;
            if(c==10){
                if(!descartar&&linha.toString().matches("[0-9]{1,4}\\r?")){
                    int valor=Integer.parseInt(linha.toString().trim());
                    if(valor<=1023)valores.add(valor);
                }
                linha.setLength(0);descartar=false;
            }else if(!descartar){
                if(linha.length()>=128){linha.setLength(0);descartar=true;}
                else linha.append((char)c);
            }
        }
        return valores;
    }
}
