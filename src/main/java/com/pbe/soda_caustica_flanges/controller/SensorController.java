package com.pbe.soda_caustica_flanges.controller;

import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.repository.FlangeRepository;
import com.pbe.soda_caustica_flanges.service.SensorService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/sensores")
public class SensorController {

    private final SensorService sensorService;
    private final FlangeRepository flangeRepository;

    public SensorController(
            SensorService sensorService,
            FlangeRepository flangeRepository) {
        this.sensorService = sensorService;
        this.flangeRepository = flangeRepository;
    }

    @GetMapping
    public String gestao(
            Model model,
            @RequestParam(required = false) String sucesso,
            @RequestParam(required = false) String erro) {
        prepararPagina(model, new SensorDTO(), sucesso, erro);
        return "sensor/gestao";
    }

    @GetMapping("/editar/{id}")
    public String editar(@PathVariable Long id, Model model) {
        Sensor sensor = sensorService.buscarPorId(id);
        prepararPagina(model, new SensorDTO(sensor), null, null);
        return "sensor/gestao";
    }

    @PostMapping("/salvar")
    public String salvar(
            @Valid @ModelAttribute("sensorDTO") SensorDTO sensorDTO,
            BindingResult result,
            Model model) {

        if (result.hasErrors()) {
            prepararPagina(model, sensorDTO, null, null);
            return "sensor/gestao";
        }

        try {
            boolean edicao = sensorDTO.getId() != null;
            sensorService.salvar(sensorDTO);
            return "redirect:/sensores?sucesso=" + (edicao ? "atualizado" : "cadastrado");
        } catch (IllegalArgumentException e) {
            prepararPagina(model, sensorDTO, null, e.getMessage());
            return "sensor/gestao";
        }
    }

    @PostMapping("/token/{id}")
    public String gerarToken(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes) {
        try {
            String token = sensorService.gerarTokenHardware(id);
            Sensor sensor = sensorService.buscarPorId(id);
            redirectAttributes.addFlashAttribute("tokenGerado", token);
            redirectAttributes.addFlashAttribute("codigoSensorToken", sensor.getCodigoIdentificacao());
            return "redirect:/sensores";
        } catch (IllegalArgumentException e) {
            return "redirect:/sensores?erro=" + java.net.URLEncoder.encode(
                    e.getMessage(), java.nio.charset.StandardCharsets.UTF_8
            );
        }
    }

    private void prepararPagina(
            Model model,
            SensorDTO sensorDTO,
            String sucesso,
            String erro) {

        List<Sensor> sensores = sensorService.listarTodos();

        // O atributo Java da entidade chama-se "nome_flange".
        // Evitamos Sort por esse nome porque o Spring Data interpreta "_"
        // como separador de propriedades aninhadas (nome.flange).
        List<Flange> flanges = flangeRepository.findAll();
        flanges.sort(Comparator.comparing(
                Flange::getNome_flange,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)
        ));

        Map<Long, List<Sensor>> porFlange = sensores.stream()
                .filter(sensor -> sensor.getFlange() != null)
                .collect(Collectors.groupingBy(
                        sensor -> sensor.getFlange().getId()
                ));

        List<SensorFlangeResumoDTO> cobertura = new ArrayList<>();

        for (Flange flange : flanges) {
            List<Sensor> vinculados = porFlange.getOrDefault(flange.getId(), List.of());
            List<TipoSensor> tipos = vinculados.stream()
                    .map(Sensor::getTipo)
                    .filter(tipo -> tipo != null)
                    .distinct()
                    .toList();

            long instalados = vinculados.stream()
                    .filter(sensor -> sensor.getStatus() == StatusSensor.INSTALADO)
                    .count();

            cobertura.add(new SensorFlangeResumoDTO(
                    flange.getId(),
                    flange.getNome_flange(),
                    flange.getUnidade() == null
                            ? "Sem unidade"
                            : flange.getUnidade().getNome(),
                    vinculados.size(),
                    instalados,
                    tipos
            ));
        }

        long sensoresInstalados = sensores.stream()
                .filter(sensor -> sensor.getStatus() == StatusSensor.INSTALADO)
                .count();

        long sensoresManutencao = sensores.stream()
                .filter(sensor -> sensor.getStatus() == StatusSensor.EM_MANUTENCAO)
                .count();

        long calibracoesVencidas = sensores.stream()
                .filter(Sensor::isCalibracaoVencida)
                .count();

        long flangesSemSensor = cobertura.stream()
                .filter(resumo -> resumo.getTotalSensores() == 0)
                .count();

        model.addAttribute("sensorDTO", sensorDTO);
        model.addAttribute("sensores", sensores);
        model.addAttribute("flanges", flanges);
        model.addAttribute("flangesDisponiveis", flanges.stream()
                .filter(flange -> (flange.isAtivo() && (flange.getUnidade() == null
                        || flange.getUnidade().isAtivo()))
                        || (sensorDTO.getFlangeId() != null
                        && flange.getId().equals(sensorDTO.getFlangeId())))
                .toList());
        model.addAttribute("coberturaFlanges", cobertura);
        // Não apagar tipos antigos do enum: o banco pode conter sensores históricos.
        // Para novos registros e conversões, apresentar apenas o tipo de gás.
        List<TipoSensor> tiposPermitidos = new ArrayList<>();
        tiposPermitidos.add(TipoSensor.DETECCAO_GAS);
        if (sensorDTO.getId() != null
                && sensorDTO.getTipo() != null
                && sensorDTO.getTipo() != TipoSensor.DETECCAO_GAS) {
            tiposPermitidos.clear();
            tiposPermitidos.add(sensorDTO.getTipo());
        }
        model.addAttribute("tiposSensor", tiposPermitidos);
        model.addAttribute("statusSensores", StatusSensor.values());
        model.addAttribute("totalSensores", sensores.size());
        model.addAttribute("sensoresInstalados", sensoresInstalados);
        model.addAttribute("sensoresManutencao", sensoresManutencao);
        model.addAttribute("calibracoesVencidas", calibracoesVencidas);
        model.addAttribute("flangesSemSensor", flangesSemSensor);
        model.addAttribute("sucesso", sucesso);
        model.addAttribute("erro", erro);
    }
}
