package com.pbe.soda_caustica_flanges.model;

/** Faixas experimentais de contagens ADC de 10 bits. Não são limites de segurança. */
public final class FaixasAdc {
    public static final int MINIMO = 0;
    public static final int MAXIMO = 1023;
    public static final int ATENCAO_PADRAO = 350;
    public static final int CRITICO_PADRAO = 650;
    public static final int HISTERESE = 20;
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
