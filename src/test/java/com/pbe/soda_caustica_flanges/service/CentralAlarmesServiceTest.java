package com.pbe.soda_caustica_flanges.service;

import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CentralAlarmesServiceTest {
    private UsuarioRepository usuarios;
    private IncidenteRepository incidentes;
    private UsuarioAuditoriaService auditoria;
    private CentralAlarmesService service;
    private Authentication auth;
    private Usuario admin, user;
    private Flange flange;

    @BeforeEach void preparar() {
        usuarios=mock(UsuarioRepository.class);
        incidentes=mock(IncidenteRepository.class);
        auditoria=mock(UsuarioAuditoriaService.class); auth=mock(Authentication.class);
        service=new CentralAlarmesService(usuarios,incidentes,auditoria);
        admin=new Usuario("Admin","admin@example.com","hash",Role.ADMIN,true,null);
        Unidade u=new Unidade("A","Setor A",true); u.setId(1L);
        user=new Usuario("User","user@example.com","hash",Role.USER,true,u);
        flange=new Flange(); flange.setId(12L); flange.setNomeFlange("FL-012"); flange.setLocalizacao("Setor A");
        flange.setStatus(StatusFlange.NORMAL); flange.setUnidade(u);
        when(auth.isAuthenticated()).thenReturn(true);
    }

    private void login(Usuario u) {
        when(auth.getName()).thenReturn(u.getEmail());
        when(usuarios.findByEmail(u.getEmail())).thenReturn(Optional.of(u));
    }

    @Test void usuarioSoConsultaUnidade() {
        login(user);
        when(incidentes.findByFlange_Unidade_IdAndDataHoraIsNotNullAndNormalizadoEmIsNullOrderByDataHoraDesc(1L)).thenReturn(List.of());
        when(incidentes.findTop6ByFlange_Unidade_IdAndDataHoraIsNotNullOrderByDataHoraDesc(1L)).thenReturn(List.of());
        assertTrue(service.painel(auth).ativos().isEmpty());
        assertTrue(service.painel(auth).recentes().isEmpty());
        verify(incidentes,never()).findByDataHoraIsNotNullAndNormalizadoEmIsNullOrderByDataHoraDesc();
    }

    @Test void reconhecerRealNaoAlteraFlangeENaoConsultaTestes() {
        login(user);
        Incidente i=new Incidente(); i.setId(8L);i.setFlange(flange); i.setDataHora(LocalDateTime.now());i.setStatusAlarme(StatusAlarme.DISPARADO);
        when(incidentes.findById(8L)).thenReturn(Optional.of(i));
        when(incidentes.reconhecerAtivo(eq(8L),eq(StatusAlarme.DISPARADO),eq(StatusAlarme.RECONHECIDO),any(LocalDateTime.class),eq(user.getEmail()),eq("Verificação iniciada"))).thenReturn(1);
        service.reconhecerReal(auth,8L,"Verificação iniciada");
        assertEquals(StatusFlange.NORMAL,flange.getStatus());
    }

    @Test void ocorrenciaRealReconhecidaPermaneceAtivaSemSom() {
        Incidente i=new Incidente(); i.setId(8L);i.setFlange(flange);i.setDataHora(LocalDateTime.now());i.setStatusAlarme(StatusAlarme.RECONHECIDO);
        AlarmePainelDTO dto=AlarmePainelDTO.real(i);
        assertTrue(dto.ativo());assertFalse(dto.sonoro());assertFalse(dto.teste());assertEquals("real:8",dto.chave());
    }
}
