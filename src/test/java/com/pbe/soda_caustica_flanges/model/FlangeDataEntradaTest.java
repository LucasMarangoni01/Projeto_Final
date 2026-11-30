package com.pbe.soda_caustica_flanges.model;

import org.junit.jupiter.api.Test;
import org.springframework.beans.MutablePropertyValues;
import org.springframework.format.support.DefaultFormattingConversionService;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.bind.WebDataBinder;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FlangeDataEntradaTest {

    @Test
    void campoIsoDoFormularioPreservaDataEmLocaleBrasileiro() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("pt-BR"));
        try {
            Flange flange = new Flange();
            WebDataBinder binder = new WebDataBinder(flange, "flange");
            binder.setConversionService(new DefaultFormattingConversionService());
            binder.bind(new MutablePropertyValues(Map.of("dataEntrada", "2024-02-29")));
            assertFalse(binder.getBindingResult().hasErrors());
            assertEquals(LocalDate.of(2024, 2, 29), flange.getDataEntrada());

            binder.bind(new MutablePropertyValues(Map.of("dataEntrada", "2023-12-07")));
            assertFalse(binder.getBindingResult().hasErrors());
            assertEquals(LocalDate.of(2023, 12, 7), flange.getDataEntrada());
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }
    }

    @Test
    void dataInvalidaNaoEhSubstituidaPelaDataAtual() {
        Flange flange = new Flange();
        WebDataBinder binder = new WebDataBinder(flange, "flange");
        binder.setConversionService(new DefaultFormattingConversionService());
        binder.bind(new MutablePropertyValues(Map.of("dataEntrada", "2024-99-99")));
        assertTrue(binder.getBindingResult().hasFieldErrors("dataEntrada"));
        assertNull(flange.getDataEntrada());
    }
}
