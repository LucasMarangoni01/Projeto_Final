package com.pbe.soda_caustica_flanges.controller;

import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.repository.*;
import com.pbe.soda_caustica_flanges.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class FlangeControllerSalvarTest {
    private FlangeRepository flanges;
    private FotoFlangeService fotos;
    private VinculoSensorGasService vinculos;
    private Authentication auth;
    private MockMvc mvc;
    private Unidade unidade;

    @BeforeEach
    void preparar() {
        flanges = mock(FlangeRepository.class);
        fotos = mock(FotoFlangeService.class);
        vinculos = mock(VinculoSensorGasService.class);
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        UnidadeRepository unidades = mock(UnidadeRepository.class);
        auth = mock(Authentication.class);
        when(auth.getName()).thenReturn("admin@exemplo.com");
        when(usuarios.findByEmail("admin@exemplo.com")).thenReturn(Optional.of(
                new Usuario("Admin", "admin@exemplo.com", "hash", Role.ADMIN, true, null)));
        unidade = new Unidade("Unidade", "Laboratório", true);
        unidade.setId(1L);
        when(unidades.findById(1L)).thenReturn(Optional.of(unidade));
        when(vinculos.opcoes(nullable(Long.class))).thenReturn(List.of());
        mvc = MockMvcBuilders.standaloneSetup(new FlangeController(flanges, usuarios,
                unidades, mock(ManutencaoRepository.class), mock(SensorRepository.class),
                mock(IncidenteRepository.class), fotos, vinculos)).build();
    }

    private MockHttpServletRequestBuilder formulario() {
        return post("/flange/salvar").principal(auth)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("nome_flange", "FL-ATUALIZADA")
                .param("localizacao", "Laboratório")
                .param("temp_ambiente", "25")
                .param("dataEntrada", "2026-12-01")
                .param("unidadeId", "1")
                .param("sensorGasId", "7")
                .param("confirmarInstalacao", "true")
                .param("vinculosOriginais", "");
    }

    @Test
    void cadastraTextoESensorSemArquivo() throws Exception {
        mvc.perform(formulario()).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/flange/listagem?sucesso=cadastrada"));
        ArgumentCaptor<Flange> captor = ArgumentCaptor.forClass(Flange.class);
        verify(vinculos).salvar(captor.capture(), eq("7"), eq(true), eq(""));
        assertEquals("FL-ATUALIZADA", captor.getValue().getNomeFlange());
        assertNull(captor.getValue().getFoto());
        verifyNoInteractions(fotos);
    }

    @Test
    void alteraTextoESensorPreservandoFotoAnterior() throws Exception {
        Flange existente = new Flange();
        existente.setId(9L);
        existente.setUnidade(unidade);
        existente.setNomeFlange("FL-ANTIGA");
        existente.setFoto("foto-original.jpg");
        existente.setDataEntrada(LocalDate.of(2026, 1, 1));
        when(flanges.findById(9L)).thenReturn(Optional.of(existente));
        mvc.perform(formulario().param("id", "9"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/flange/listagem?sucesso=atualizada"));
        ArgumentCaptor<Flange> captor = ArgumentCaptor.forClass(Flange.class);
        verify(vinculos).salvar(captor.capture(), eq("7"), eq(true), eq(""));
        assertEquals("FL-ATUALIZADA", captor.getValue().getNomeFlange());
        assertEquals("foto-original.jpg", captor.getValue().getFoto());
        verifyNoInteractions(fotos);
    }
}
