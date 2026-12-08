package com.pbe.soda_caustica_flanges;

import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Requer MySQL de TESTE descartável. Nunca executado no banco local por padrão.
 * A execução é habilitada apenas quando TEST_MYSQL_URL está definida no CI.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "spring.jpa.hibernate.ddl-auto=create-drop",
                "spring.jpa.show-sql=false",
                "app.mqtt.enabled=false",
                "app.telemetria.serial.enabled=false"
        })
@EnabledIfEnvironmentVariable(named = "TEST_MYSQL_URL", matches = ".+")
@Transactional
class MySqlPersistenceIntegrationTest {

    @Autowired private UnidadeRepository unidades;
    @Autowired private FlangeRepository flanges;
    @Autowired private SensorRepository sensores;
    @Autowired private LeituraSensorRepository leituras;
    @Autowired private IncidenteRepository incidentes;
    @Autowired private TesteEmergenciaRepository testes;
    @Autowired private jakarta.persistence.EntityManager em;
    @Autowired private com.pbe.soda_caustica_flanges.service.VinculoSensorGasService vinculos;

    @Test
    void consultasDoDashboardRetornamSomenteLeiturasAtuais() {
        Unidade unidade = unidades.save(new Unidade("Teste Integração A", "Laboratório", true));
        Flange flange = criarFlange(unidade, "F-001");
        Sensor sensor = criarSensor(flange, "SNS_INTEGRACAO_001");

        List<LeituraSensor> lancamentos = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            LeituraSensor leitura = new LeituraSensor();
            leitura.setSensor(sensor);
            leitura.setFlange(flange);
            leitura.setCodigoMensagem("mysql_teste_msg_" + String.format("%04d", i));
            leitura.setTemperatura(20.0 + i);
            leitura.setRecebidaEm(LocalDateTime.of(2026, 11, 17, 9, 0).plusSeconds(i));
            lancamentos.add(leitura);
        }
        leituras.saveAllAndFlush(lancamentos);

        List<LeituraSensor> ultimas = leituras.findUltimasPorFlanges(List.of(flange.getId()));
        assertEquals(1, ultimas.size());
        assertEquals(32.0, ultimas.getFirst().getTemperatura());

        List<LeituraSensor> dezRecentes = leituras
                .findTop10ByFlange_IdInOrderByRecebidaEmDesc(List.of(flange.getId()));
        assertEquals(10, dezRecentes.size());
        assertEquals(32.0, dezRecentes.getFirst().getTemperatura());
    }

    @Test
    void incidentesPermanecemVinculadosEIsoladosPorUnidade() {
        Unidade unidadeA = unidades.save(new Unidade("Teste Integração A", "Setor A", true));
        Unidade unidadeB = unidades.save(new Unidade("Teste Integração B", "Setor B", true));
        Flange flangeA = criarFlange(unidadeA, "F-101");
        Flange flangeB = criarFlange(unidadeB, "F-102");

        Incidente incidenteA = criarIncidente(flangeA);
        Incidente incidenteB = criarIncidente(flangeB);
        incidentes.saveAllAndFlush(List.of(incidenteA, incidenteB));

        assertEquals(2, incidentes.countByDataHoraIsNotNullAndNormalizadoEmIsNull());
        assertEquals(1, incidentes.countByFlange_Unidade_IdAndDataHoraIsNotNullAndNormalizadoEmIsNull(
                unidadeA.getId()));
        assertEquals(1, incidentes.findByFlange_Unidade_IdAndDataHoraIsNotNullOrderByDataHoraDesc(
                unidadeB.getId()).size());
    }

    @Test
    void exercicioPersistidoNaoEntraNasEstatisticasNemEncerraAlarmeReal() {
        Unidade unidade = unidades.save(new Unidade("Teste Exercício", "Setor A", true));
        Flange flange = criarFlange(unidade, "F-201");
        Incidente incidente = incidentes.saveAndFlush(criarIncidente(flange));
        Long idReal = incidente.getId();
        TesteEmergencia teste = testes.saveAndFlush(new TesteEmergencia(flange,
                TesteEmergencia.Tipo.VAZAMENTO, TesteEmergencia.Gravidade.CRITICA,
                "admin@example.com", LocalDateTime.now()));
        Long idTeste = teste.getId();
        assertEquals(1, incidentes.countByDataHoraIsNotNullAndNormalizadoEmIsNull());
        assertEquals(1, testes.findByEstadoNotOrderByDetectadoEmDesc(StatusAlarme.NORMALIZADO).size());
        teste.reconhecer("admin@example.com", LocalDateTime.now());
        teste.atender("admin@example.com", LocalDateTime.now());
        teste.encerrar("admin@example.com", LocalDateTime.now());
        testes.saveAndFlush(teste);
        em.clear();
        assertTrue(incidentes.findById(idReal).orElseThrow().isAlarmeAtivo());
        assertEquals(StatusFlange.NORMAL, flanges.findById(flange.getId()).orElseThrow().getStatus());
        assertEquals(StatusAlarme.NORMALIZADO, testes.findById(idTeste).orElseThrow().getEstado());
        assertEquals(1, testes.findTop20ByEstadoOrderByDetectadoEmDesc(StatusAlarme.NORMALIZADO).size());
        assertEquals(1, incidentes.countByDataHoraIsNotNullAndNormalizadoEmIsNull());
    }

    @Test
    void reconhecimentoEAtendimentoAtomicosNaoNormalizamOcorrencia() {
        Unidade unidade = unidades.save(new Unidade("Teste Atendimento", "Setor B", true));
        Flange flange = criarFlange(unidade, "F-202");
        Long id = incidentes.saveAndFlush(criarIncidente(flange)).getId();
        LocalDateTime agora = LocalDateTime.now();
        assertEquals(1, incidentes.reconhecerAtivo(id, StatusAlarme.DISPARADO, StatusAlarme.RECONHECIDO, agora, "operador@example.com", "Verificação"));
        assertEquals(0, incidentes.reconhecerAtivo(id, StatusAlarme.DISPARADO, StatusAlarme.RECONHECIDO, agora, "operador@example.com", "Repetido"));
        assertEquals(1, incidentes.marcarEmAtendimento(id, StatusAlarme.RECONHECIDO, StatusAlarme.EM_MANUTENCAO, agora, "operador@example.com"));
        em.clear();
        Incidente atualizado = incidentes.findById(id).orElseThrow();
        assertTrue(atualizado.isAlarmeAtivo());
        assertEquals(StatusAlarme.EM_MANUTENCAO, atualizado.getStatusAlarme());
        assertEquals("operador@example.com", atualizado.getAtendimentoPorEmail());
        assertEquals("Verificação", atualizado.getJustificativaReconhecimento());
    }

    @Test
    void vinculoOpcionalSubstituicaoEHistorico() {
        Unidade unidade = unidades.save(new Unidade("Teste Vínculo", "Laboratório", true));
        Flange a = criarFlange(unidade, "F-GAS-01");
        Flange b = criarFlange(unidade, "F-GAS-02");
        Sensor primeiro = new Sensor();
        primeiro.setTipo(TipoSensor.DETECCAO_GAS);
        primeiro.setCodigoIdentificacao("GAS-LIVRE-01");
        sensores.saveAndFlush(primeiro);
        Sensor segundo = new Sensor();
        segundo.setTipo(TipoSensor.DETECCAO_GAS);
        segundo.setCodigoIdentificacao("GAS-LIVRE-02");
        sensores.saveAndFlush(segundo);
        assertEquals(0, sensores.countByFlange_Id(a.getId()));
        vinculos.salvar(a, primeiro.getId().toString());
        assertEquals(a.getId(), primeiro.getFlange().getId());
        assertEquals(1, sensores.countByFlange_Id(a.getId()));
        // Registro sintético apenas no banco descartável, sem emitir telemetria.
        LeituraSensor antiga = new LeituraSensor();
        antiga.setSensor(primeiro);
        antiga.setFlange(a);
        antiga.setCodigoMensagem("fixture-vinculo");
        antiga.setRecebidaEm(LocalDateTime.now().plusSeconds(1));
        antiga.setTemperatura(20.0);
        leituras.saveAndFlush(antiga);
        vinculos.salvar(a, segundo.getId().toString());
        assertNull(primeiro.getFlange());
        assertEquals(a.getId(), segundo.getFlange().getId());
        vinculos.salvar(b, primeiro.getId().toString());
        assertEquals(b.getId(), primeiro.getFlange().getId());
        assertTrue(leituras.findUltimasPorSensores(List.of(primeiro.getId())).isEmpty());
        assertEquals(a.getId(), leituras.findById(antiga.getId()).orElseThrow().getFlange().getId());
        vinculos.salvar(b, "");
        assertNull(primeiro.getFlange());
        assertEquals(0, sensores.countByFlange_Id(b.getId()));
    }

    @Test
    void cadastroNovoComSensorEOutroSemSensor() {
        Unidade unidade = unidades.save(new Unidade("Teste Cadastro Gás", "Laboratório", true));
        Sensor livre = new Sensor();
        livre.setTipo(TipoSensor.DETECCAO_GAS);
        livre.setCodigoIdentificacao("GAS-CAD-NOVO");
        sensores.saveAndFlush(livre);
        Flange dados = new Flange();
        dados.setNomeFlange("F-NOVO-GAS");
        dados.setLocalizacao("Laboratório");
        dados.setDataEntrada(LocalDate.now());
        dados.setTempAmbiente(22.0);
        dados.setUnidade(unidade);
        Flange novo = vinculos.salvar(dados, livre.getId().toString());
        assertEquals(novo.getId(), livre.getFlange().getId());
        Flange sem = new Flange();
        sem.setNomeFlange("F-NOVO-SEM");
        sem.setLocalizacao("Laboratório");
        sem.setDataEntrada(LocalDate.now());
        sem.setTempAmbiente(22.0);
        sem.setUnidade(unidade);
        Flange salvoSem = vinculos.salvar(sem, "");
        assertEquals(0, sensores.countByFlange_Id(salvoSem.getId()));
        vinculos.salvar(salvoSem, livre.getId().toString());
        assertEquals(1, sensores.countByFlange_Id(salvoSem.getId()));
        assertEquals(1, sensores.countByFlange_Id(novo.getId()));
        assertEquals(1, sensores.findByFlange_IdIn(List.of(novo.getId(), salvoSem.getId())).size());
        assertEquals(novo.getId(), livre.getFlange().getId());
    }

    @Autowired private com.pbe.soda_caustica_flanges.service.SensorService inventario;

    @Test
    void inventarioLivrePersisteEditaVinculaEArquiva() {
        Unidade unidade = unidades.save(new Unidade("Teste Inventário", "Laboratório", true));
        Flange flange = criarFlange(unidade, "F-INV");
        SensorDTO dto = new SensorDTO();
        dto.setNomeSensor("Instrumento X");
        dto.setModelo("Modelo livre");
        dto.setTipoDescritivo("Categoria personalizada");
        dto.setCodigoIdentificacao("IGNORADO");
        Sensor sensor = inventario.salvar(dto);
        Long id = sensor.getId();
        String codigo = sensor.getCodigoIdentificacao();
        assertTrue(codigo.matches("SENSOR-[0-9]{4,}"));
        em.clear();
        Sensor recarregado = sensores.findById(id).orElseThrow();
        assertEquals("Categoria personalizada", recarregado.getTipoDescritivo());
        assertNull(recarregado.getFlange());
        assertTrue(vinculos.opcoes(flange.getId()).stream().anyMatch(o -> o.id().equals(id)));
        SensorDTO editado = new SensorDTO(recarregado);
        editado.setNomeSensor("Instrumento atualizado");
        inventario.salvar(editado);
        vinculos.salvar(flanges.findById(flange.getId()).orElseThrow(), id.toString());
        assertEquals(flange.getId(), sensores.findById(id).orElseThrow().getFlange().getId());
        assertThrows(IllegalArgumentException.class, () -> inventario.excluir(id));
        vinculos.salvar(flanges.findById(flange.getId()).orElseThrow(), "");
        inventario.excluir(id);
        em.clear();
        Sensor arquivado = sensores.findById(id).orElseThrow();
        assertTrue(arquivado.isArquivado());
        assertEquals("Instrumento atualizado", arquivado.getNomeSensor());
        assertTrue(vinculos.opcoes(flange.getId()).stream().noneMatch(o -> o.id().equals(id)));
        assertTrue(sensores.existsByCodigoIdentificacaoIgnoreCase(codigo));
        Sensor outro = inventario.salvar(dto);
        assertNotEquals(codigo, outro.getCodigoIdentificacao());
        assertTrue(outro.getCodigoIdentificacao().matches("SENSOR-[0-9]{4,}"));
    }

    @Test
    void dataPersonalizadaEInstalacaoAutomaticaPersistemSemInventarComunicacao() {
        Unidade unidade = unidades.save(new Unidade("Teste data e instalação", "Laboratório", true));
        Sensor sensor = new Sensor();
        sensor.setTipo(TipoSensor.INVENTARIO_GENERICO);
        sensor.setCodigoIdentificacao("TESTE-DATA-INST");
        sensor.setModelo("Modelo de teste");
        sensores.saveAndFlush(sensor);
        Long sensorId = sensor.getId();

        Flange nova = new Flange();
        nova.setNomeFlange("F-DATA");
        nova.setLocalizacao("Laboratório");
        nova.setTempAmbiente(20.0);
        nova.setUnidade(unidade);
        nova.setDataEntrada(LocalDate.of(2024, 2, 29));
        Long flangeId = vinculos.salvar(nova, sensorId.toString()).getId();
        em.clear();
        Flange salva = flanges.findById(flangeId).orElseThrow();
        assertEquals(LocalDate.of(2024, 2, 29), salva.getDataEntrada());
        Sensor instalado = sensores.findById(sensorId).orElseThrow();
        assertEquals(StatusSensor.INSTALADO, instalado.getStatus());
        assertNotNull(instalado.getDataInstalacao());
        assertNull(instalado.getTokenHardwareHash());
        assertEquals("Aguardando dados", vinculos.resumoPorFlange(List.of(flangeId)).get(flangeId).getFirst().comunicacao());

        // Objeto separado reproduz os dados recebidos do formulário de edição.
        Flange alteracao = new Flange();
        alteracao.setId(flangeId);
        alteracao.setNomeFlange(salva.getNomeFlange());
        alteracao.setLocalizacao(salva.getLocalizacao());
        alteracao.setTempAmbiente(salva.getTempAmbiente());
        alteracao.setUnidade(salva.getUnidade());
        alteracao.setDataEntrada(LocalDate.of(2023, 12, 7));
        vinculos.salvar(alteracao, sensorId.toString(), false);
        em.clear();
        assertEquals(LocalDate.of(2023, 12, 7), flanges.findById(flangeId).orElseThrow().getDataEntrada());
        assertEquals(StatusSensor.INSTALADO, sensores.findById(sensorId).orElseThrow().getStatus());
        vinculos.salvar(flanges.findById(flangeId).orElseThrow(), "", false);
        em.clear();
        assertNull(sensores.findById(sensorId).orElseThrow().getFlange());
        assertEquals(StatusSensor.CADASTRADO, sensores.findById(sensorId).orElseThrow().getStatus());
        assertTrue(vinculos.resumoPorFlange(List.of(flangeId)).isEmpty());
    }

    @Test
    void sensorCompartilhadoPreservaVinculosEInstalacaoAoDesvincular() {
        Unidade unidade = unidades.save(new Unidade("Inventário consulta", "Laboratório", true));
        Flange a = criarFlange(unidade, "F-OPCAO-A");
        Flange b = criarFlange(unidade, "F-OPCAO-B");
        Sensor sensor = new Sensor();
        sensor.setTipo(TipoSensor.INVENTARIO_GENERICO);
        sensor.setCodigoIdentificacao("OPCAO-A");
        sensores.saveAndFlush(sensor);
        Long id = sensor.getId();
        vinculos.salvar(a, id.toString());
        var ocupado = vinculos.opcoes(b.getId()).stream().filter(o -> o.id().equals(id)).findFirst().orElseThrow();
        assertTrue(ocupado.selecionavel());
        assertTrue(ocupado.situacao().contains("compartilhamento"));
        vinculos.salvar(b, id.toString());
        vinculos.salvar(b, id.toString(), true);
        em.flush();
        em.clear();
        assertEquals(2, sensores.findById(id).orElseThrow().getFlangesVinculadas().size());
        assertEquals(1, sensores.findByFlange_IdIn(List.of(a.getId(), b.getId())).size());
        assertEquals(1, vinculos.resumoPorFlange(List.of(a.getId(), b.getId())).get(b.getId()).size());
        assertEquals(1, vinculos.resumoPorFlange(List.of(a.getId(), b.getId())).get(a.getId()).size());
        var atual = vinculos.opcoes(a.getId()).stream().filter(o -> o.id().equals(id)).findFirst().orElseThrow();
        assertTrue(atual.vinculado());
        assertTrue(atual.selecionavel());
        assertTrue(atual.confirmavel());
        assertTrue(atual.instalado());
        var dataInstalacao = sensores.findById(id).orElseThrow().getDataInstalacao();
        vinculos.salvar(a, id.toString(), true);
        assertEquals(dataInstalacao, sensores.findById(id).orElseThrow().getDataInstalacao());
        vinculos.salvar(a, "");
        em.flush();
        em.clear();
        assertEquals(0, sensores.countByFlange_Id(a.getId()));
        assertEquals(1, sensores.countByFlange_Id(b.getId()));
        assertEquals(StatusSensor.INSTALADO, sensores.findById(id).orElseThrow().getStatus());
        assertEquals(dataInstalacao, sensores.findById(id).orElseThrow().getDataInstalacao());
        assertTrue(vinculos.opcoes(b.getId()).stream().anyMatch(o -> o.id().equals(id) && o.vinculado()));
        assertThrows(IllegalArgumentException.class, () -> inventario.excluir(id));
        vinculos.salvar(b, "");
        em.flush();
        em.clear();
        assertEquals(0, sensores.countByFlange_Id(b.getId()));
        assertEquals(StatusSensor.CADASTRADO, sensores.findById(id).orElseThrow().getStatus());
    }

    @Autowired private com.pbe.soda_caustica_flanges.service.TelemetriaBancadaService bancada;

    @Test
    void amostraAutenticadaCompartilhadaPersisteSemGerarAlarmeEExpira() {
        Unidade unidade = unidades.save(new Unidade("Bancada teste", "Laboratório", true));
        Flange a = criarFlange(unidade,"F-BANCADA-A");
        Flange b = criarFlange(unidade,"F-BANCADA-B");
        Sensor sensor = new Sensor();
        sensor.setTipo(TipoSensor.INVENTARIO_GENERICO);
        sensor.setCodigoIdentificacao("BANCADA-TESTE-01");
        sensores.saveAndFlush(sensor);
        Long id = sensor.getId();
        vinculos.salvar(a,id.toString());
        vinculos.salvar(b,id.toString());
        assertEquals(StatusSensor.INSTALADO,sensor.getStatus());
        String token = inventario.gerarTokenHardware(id);
        TelemetriaDTO dados = new TelemetriaDTO();
        dados.setToken(token);
        dados.setIdMensagem("amostra_teste_01");
        dados.setValorBruto(123);
        dados.setColetadaEmEpochMs(java.time.Instant.now().toEpochMilli());
        assertTrue(bancada.receber("BANCADA-TESTE-01",dados));
        assertFalse(bancada.receber("BANCADA-TESTE-01",dados));
        em.flush();
        em.clear();
        Sensor salvo = sensores.findById(id).orElseThrow();
        assertEquals(123,salvo.getUltimoValorBruto());
        var resumo = vinculos.resumoPorFlange(List.of(a.getId(),b.getId()));
        assertEquals("Online",resumo.get(a.getId()).getFirst().comunicacao());
        assertEquals("Online",resumo.get(b.getId()).getFirst().comunicacao());
        var expirado = EstadoComunicacaoSensor.avaliar(List.of(salvo),java.util.Map.of(),
                salvo.getUltimaAmostraBancadaEm().plusSeconds(61),15);
        assertEquals("Sem comunicação",expirado.getComunicacao());
        assertEquals(StatusSensor.INSTALADO,salvo.getStatus());
        dados.setIdMensagem("amostra_teste_02");
        dados.setColetadaEmEpochMs(java.time.Instant.now().toEpochMilli());
        assertTrue(bancada.receber("BANCADA-TESTE-01",dados));
        assertEquals("Online",vinculos.resumoPorFlange(List.of(b.getId())).get(b.getId()).getFirst().comunicacao());
        assertEquals(StatusFlange.NORMAL,flanges.findById(a.getId()).orElseThrow().getStatus());
        assertEquals(StatusFlange.NORMAL,flanges.findById(b.getId()).orElseThrow().getStatus());
    }

    @Test
    void seletorExcluiInstrumentacaoLegadaSemApagarRegistro() {
        Unidade unidade = unidades.save(new Unidade("Teste seletor legado", "Laboratório", true));
        Flange flange = criarFlange(unidade, "F-LEGADO");
        Sensor legado = criarSensor(flange, "COD-MK-TESTE");
        Sensor novo = new Sensor();
        novo.setTipo(TipoSensor.INVENTARIO_GENERICO);
        novo.setCodigoIdentificacao("SENSOR-SELETOR-TESTE");
        sensores.saveAndFlush(novo);
        Long legadoId = legado.getId();
        Long novoId = novo.getId();
        em.clear();
        assertTrue(vinculos.opcoes(flange.getId()).stream().noneMatch(o -> o.id().equals(legadoId)));
        assertTrue(vinculos.opcoes(flange.getId()).stream().anyMatch(o -> o.id().equals(novoId)));
        assertEquals(flange.getId(), sensores.findById(legadoId).orElseThrow().getFlange().getId());
    }

    @Test
    void ultimaLeituraValidaIgnoraOrigemNaoVerificadaMaisRecente() {
        Unidade unidade = unidades.save(new Unidade("Consulta válida", "Laboratório", true));
        Flange flange = criarFlange(unidade, "F-LEITURA-VALIDA");
        Sensor sensor = criarSensor(flange, "LEITURA-VALIDA");
        LocalDateTime agora = LocalDateTime.now();
        LeituraSensor valida = new LeituraSensor();
        valida.setSensor(sensor);
        valida.setFlange(flange);
        valida.setOrigem("MQTT");
        valida.setCodigoMensagem("teste-mysql-valida");
        valida.setTemperatura(20.0);
        valida.setRecebidaEm(agora.minusMinutes(1));
        leituras.saveAndFlush(valida);
        LeituraSensor demonstracao = new LeituraSensor();
        demonstracao.setSensor(sensor);
        demonstracao.setFlange(flange);
        demonstracao.setOrigem("SIMULACAO");
        demonstracao.setCodigoMensagem("teste-mysql-simulacao");
        demonstracao.setTemperatura(21.0);
        demonstracao.setRecebidaEm(agora);
        leituras.saveAndFlush(demonstracao);
        em.clear();
        var registros = leituras.findUltimasPorSensores(List.of(sensor.getId()));
        assertEquals(1, registros.size());
        assertEquals(valida.getId(), registros.getFirst().getId());
    }

    @Autowired private com.pbe.soda_caustica_flanges.service.EstadoTelemetriaService estadosAdc;

    @Test
    void faixasPadraoPersonalizadasERestauradasPersistemNoMySql(){
        Sensor sensor=new Sensor();
        sensor.setTipo(TipoSensor.INVENTARIO_GENERICO);
        sensor.setCodigoIdentificacao("SENSOR-TESTE-FAIXAS");
        Long id=sensores.saveAndFlush(sensor).getId();
        em.clear();
        Sensor padrao=sensores.findById(id).orElseThrow();
        assertEquals(350,padrao.getTelemetriaLimiteAviso());
        assertEquals(650,padrao.getTelemetriaLimiteElevado());
        estadosAdc.configurar(id,200,500);
        em.flush();em.clear();
        estadosAdc.inicializarPadroes();
        em.flush();em.clear();
        Sensor personalizado=sensores.findById(id).orElseThrow();
        assertEquals(200,personalizado.getTelemetriaLimiteAviso());
        assertEquals(500,personalizado.getTelemetriaLimiteElevado());
        assertThrows(IllegalArgumentException.class,()->personalizado.configurarFaixas(500,500));
        estadosAdc.restaurar(id);
        em.flush();em.clear();
        Sensor restaurado=sensores.findById(id).orElseThrow();
        assertEquals(350,restaurado.getTelemetriaLimiteAviso());
        assertEquals(650,restaurado.getTelemetriaLimiteElevado());
        // Simula apenas no banco descartável uma instalação anterior à configuração.
        em.createQuery("UPDATE Sensor s SET s.telemetriaLimiteAviso=NULL, s.telemetriaLimiteElevado=NULL WHERE s.id=:id")
          .setParameter("id",id).executeUpdate();
        em.clear();
        estadosAdc.inicializarPadroes();
        em.flush();em.clear();
        Sensor migrado=sensores.findById(id).orElseThrow();
        assertEquals(350,migrado.getTelemetriaLimiteAviso());
        assertEquals(650,migrado.getTelemetriaLimiteElevado());
        assertNull(migrado.getUltimaAmostraBancadaEm());
    }

    private Flange criarFlange(Unidade unidade, String nome) {
        Flange flange = new Flange();
        flange.setNomeFlange(nome);
        flange.setLocalizacao("Linha de teste");
        flange.setTempAmbiente(22.0);
        flange.setDataEntrada(LocalDate.of(2026, 1, 15));
        flange.setUnidade(unidade);
        flange.setStatus(StatusFlange.NORMAL);
        return flanges.saveAndFlush(flange);
    }

    private Sensor criarSensor(Flange flange, String codigo) {
        Sensor sensor = new Sensor();
        sensor.setCodigoIdentificacao(codigo);
        sensor.setTipo(TipoSensor.TEMPERATURA_SUPERFICIE);
        sensor.setFlange(flange);
        sensor.setStatus(StatusSensor.INSTALADO);
        return sensores.saveAndFlush(sensor);
    }

    private Incidente criarIncidente(Flange flange) {
        Incidente incidente = new Incidente();
        incidente.setAno(2026);
        incidente.setMes(java.time.Month.NOVEMBER);
        incidente.setQuantidade(1);
        incidente.setLocalizacao("Linha de teste");
        incidente.setDataHora(LocalDateTime.of(2026, 11, 17, 10, 30));
        incidente.setFlange(flange);
        incidente.setStatusAlarme(StatusAlarme.DISPARADO);
        return incidente;
    }
}
