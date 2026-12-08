package com.pbe.soda_caustica_flanges.model;

/** Faixas experimentais de contagens ADC de 10 bits. Não são limites de segurança. */
public final class FaixasAdc {
    public static final int MINIMO = 0;
    public static final int MAXIMO = 1023;
    public static final int ATENCAO_PADRAO = 350;
    public static final int CRITICO_PADRAO = 650;
    public static final int HISTERESE = 20;
    public static final int ADVERTENCIA_PADRAO=500, EMERGENCIA_PADRAO=850;
    public static Integer advertencia(Integer a,Integer c){return validas(a,c)&&c-a>=42?a+(c-a)/2:null;}
    public static Integer emergencia(Integer c){return c!=null&&c<=1002?Math.min(1023,c+Math.max(21,(1023-c+1)/2)):null;}
    public static int nivel(String faixa){
        if(faixa==null)return -1;
        return switch(faixa){case "ABAIXO_DO_LIMITE"->0;case "ATENCAO"->1;case "ADVERTENCIA"->2;case "ELEVADA"->3;case "EMERGENCIA"->4;default->-1;};
    }
    public static String nome(int n){return new String[]{"ABAIXO_DO_LIMITE","ATENCAO","ADVERTENCIA","ELEVADA","EMERGENCIA"}[n];}
    public static void validarCinco(Integer a,Integer w,Integer c,Integer e){
        validar(a,c);
        if(w==null||e==null||w<a+21||w>c-21||e<c+21||e>1023)
            throw new IllegalArgumentException("Informe quatro limites crescentes, separados por pelo menos 21 ADC, até 1023.");
    }
    private FaixasAdc() {}
    public static boolean validas(Integer aviso, Integer elevado) {
        return aviso != null && elevado != null && aviso >= HISTERESE
                && aviso <= MAXIMO && elevado <= MAXIMO && elevado >= MINIMO
                && elevado - aviso > HISTERESE;
    }
    public static void validar(Integer aviso, Integer elevado) {
        if (!validas(aviso, elevado))
            throw new IllegalArgumentException("Informe limites inteiros entre 20 e 1023, com o início da faixa crítica pelo menos 21 contagens acima do início da atenção. As faixas são contínuas de 0 a 1023.");
    }
}
