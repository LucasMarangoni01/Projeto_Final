package com.pbe.soda_caustica_flanges.controller;

import com.pbe.soda_caustica_flanges.model.Flange;
import com.pbe.soda_caustica_flanges.model.Role;
import com.pbe.soda_caustica_flanges.model.StatusFlange;
import com.pbe.soda_caustica_flanges.model.Unidade;
import com.pbe.soda_caustica_flanges.model.Usuario;
import com.pbe.soda_caustica_flanges.repository.FlangeRepository;
import com.pbe.soda_caustica_flanges.repository.IncidenteRepository;
import com.pbe.soda_caustica_flanges.repository.ManutencaoRepository;
import com.pbe.soda_caustica_flanges.repository.SensorRepository;
import com.pbe.soda_caustica_flanges.repository.UnidadeRepository;
import com.pbe.soda_caustica_flanges.repository.UsuarioRepository;
import com.pbe.soda_caustica_flanges.service.FotoFlangeService;
import com.pbe.soda_caustica_flanges.service.VinculoSensorGasService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@Controller
public class FlangeController {

    private final FlangeRepository flangeRepository;
    private final UsuarioRepository usuarioRepository;
    private final UnidadeRepository unidadeRepository;
    private final ManutencaoRepository manutencaoRepository;
    private final SensorRepository sensorRepository;
    private final IncidenteRepository incidenteRepository;
    private final FotoFlangeService fotoFlangeService;
    private final VinculoSensorGasService vinculos;

    public FlangeController(
            FlangeRepository flangeRepository,
            UsuarioRepository usuarioRepository,
            UnidadeRepository unidadeRepository,
            ManutencaoRepository manutencaoRepository,
            SensorRepository sensorRepository,
            IncidenteRepository incidenteRepository,
            FotoFlangeService fotoFlangeService, VinculoSensorGasService vinculos) {
        this.flangeRepository = flangeRepository;
        this.usuarioRepository = usuarioRepository;
        this.unidadeRepository = unidadeRepository;
        this.manutencaoRepository = manutencaoRepository;
        this.sensorRepository = sensorRepository;
        this.incidenteRepository = incidenteRepository;
        this.fotoFlangeService = fotoFlangeService;
        this.vinculos = vinculos;
    }

    /**
     * Entrega a imagem somente a usuários autenticados e autorizados
     * a visualizar a flange da própria unidade.
     */
    @GetMapping("/flange/foto/{id}")
    public ResponseEntity<byte[]> foto(
            @PathVariable Long id,
            Authentication authentication) {

        Usuario usuario = usuarioRepository.findByEmail(authentication.getName())
                .orElse(null);
        Flange flange = flangeRepository.findById(id).orElse(null);

        if (usuario == null || flange == null || flange.getFoto() == null
                || flange.getFoto().isBlank()) {
            return ResponseEntity.notFound().build();
        }

        if (usuario.getRole() != Role.ADMIN) {
            if (usuario.getUnidade() == null || !usuario.getUnidade().isAtivo()
                    || flange.getUnidade() == null
                    || !flange.getUnidade().getId().equals(usuario.getUnidade().getId())) {
                return ResponseEntity.notFound().build();
            }
        }

        try {
            FotoFlangeService.FotoCarregada foto = fotoFlangeService.carregar(flange.getFoto());
            return ResponseEntity.ok()
                    .contentType(foto.contentType())
                    .cacheControl(CacheControl.noStore())
                    .body(foto.bytes());
        } catch (IOException | IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping("/flange/listagem")
    public String listagem(
            Model model,
            Authentication authentication,
            @RequestParam(value = "arquivadas", defaultValue = "false") boolean arquivadas) {

        Usuario usuario = usuarioRepository.findByEmail(authentication.getName()).orElseThrow();
        boolean mostrarArquivadas = usuario.getRole() == Role.ADMIN && arquivadas;

        java.util.List<Flange> lista;
        if (mostrarArquivadas) {
            lista = flangeRepository.findArquivadas();
        } else if (usuario.getRole() == Role.ADMIN) {
            lista = flangeRepository.findAtivas();
        } else if (usuario.getUnidade() == null || !usuario.getUnidade().isAtivo()) {
            lista = java.util.Collections.emptyList();
        } else {
            lista = flangeRepository.findAtivasPorUnidade(usuario.getUnidade().getId());
        }

        model.addAttribute("flanges", lista);
        model.addAttribute("resumoSensores", vinculos.resumoPorFlange(lista.stream().map(Flange::getId).toList()));
        model.addAttribute("mostrarArquivadas", mostrarArquivadas);
        model.addAttribute("ehAdmin", usuario.getRole() == Role.ADMIN);
        return "flange/listagem";
    }

    @GetMapping("/flange/opcoes-sensores")
    @ResponseBody
    public ResponseEntity<java.util.List<VinculoSensorGasService.Opcao>> opcoesSensores(
            @RequestParam(required = false) Long flangeId, Authentication authentication) {
        Usuario usuario = usuarioRepository.findByEmail(authentication.getName()).orElseThrow();
        if (!usuario.isAtivo() || usuario.getRole() != Role.ADMIN) {
            return ResponseEntity.status(403).build();
        }
        if (flangeId != null && flangeRepository.findById(flangeId).filter(Flange::isAtivo).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(vinculos.opcoes(flangeId));
    }

    @ModelAttribute("limiteFotoBytes")
    public long limiteFotoBytes() {
        return FotoFlangeService.TAMANHO_MAXIMO;
    }

    @GetMapping("/flange/cadastro")
    public String cadastro(
            Model model,
            Authentication authentication) {

        Usuario usuario =
                usuarioRepository.findByEmail(
                        authentication.getName()
                ).orElseThrow();

        Flange flange = new Flange();

        // USER não escolhe a unidade: a localização vem da unidade já vinculada.
        if (usuario.getRole() != Role.ADMIN && usuario.getUnidade() != null) {
            flange.setLocalizacao(usuario.getUnidade().getLocalizacao());
        }

        flange.setStatus(StatusFlange.NORMAL);

        // Mostra a localização cadastrada na unidade atualmente vinculada.
        if (flange.getUnidade() != null) {
            flange.setLocalizacao(flange.getUnidade().getLocalizacao());
        }

        model.addAttribute("flange", flange);
        prepararVinculos(model, flange.getId(), null);
        model.addAttribute("ehAdmin", usuario.getRole() == Role.ADMIN);
        adicionarOpcoesTecnicas(model);

        if (usuario.getRole() == Role.ADMIN) {

            model.addAttribute(
                    "unidades",
                    unidadeRepository.findAll()
                            .stream()
                            .filter(Unidade::isAtivo)
                            .toList()
            );
        }

        return "flange/cadastro";
    }

    @GetMapping("/flange/alterar/{id}")
    public String alterar(
            @PathVariable Long id,
            Model model,
            Authentication authentication) {

        Usuario usuario =
                usuarioRepository.findByEmail(
                        authentication.getName()
                ).orElseThrow();

        Flange flange =
                flangeRepository.findById(id)
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Flange inválida: " + id
                                )
                        );

        if (!flange.isAtivo()) {
            return "redirect:/flange/listagem?erro=arquivada";
        }

        if (usuario.getRole() != Role.ADMIN) {
            if (usuario.getUnidade() == null || flange.getUnidade() == null
                    || !flange.getUnidade().getId().equals(usuario.getUnidade().getId())) {
                return "redirect:/flange/listagem";
            }
        }

        model.addAttribute("flange", flange);
        prepararVinculos(model, flange.getId(), null);
        model.addAttribute("ehAdmin", usuario.getRole() == Role.ADMIN);
        adicionarOpcoesTecnicas(model);

        if (usuario.getRole() == Role.ADMIN) {

            model.addAttribute(
                    "unidades",
                    unidadeRepository.findAll()
                            .stream()
                            .filter(Unidade::isAtivo)
                            .toList()
            );
        }

        return "flange/alterar";
    }

    @PostMapping("/flange/salvar")
    public String salvar(
            @Valid Flange flange,
            BindingResult result,
            @RequestParam(
                    value = "arquivoFoto",
                    required = false
            ) MultipartFile arquivoFoto,
            @RequestParam(
                    value = "unidadeId",
                    required = false
            ) Long unidadeId,
            @RequestParam(value = "sensorGasId", required = false) String sensorGasId,
            @RequestParam(value = "confirmarInstalacao", defaultValue = "false") boolean confirmarInstalacao,
            @RequestParam(value = "vinculosOriginais", required = false) String vinculosOriginais,
            Authentication authentication,
            Model model) {

        Usuario usuario =
                usuarioRepository.findByEmail(
                        authentication.getName()
                ).orElseThrow();

        if (!usuario.isAtivo() || usuario.getRole() != Role.ADMIN) {
            return "redirect:/flange/listagem?erro=permissao";
        }
        prepararVinculos(model, flange.getId(), sensorGasId);
        model.addAttribute("confirmarInstalacao", confirmarInstalacao);
        adicionarOpcoesTecnicas(model);
        if (result.hasErrors()) {

            model.addAttribute(
                    "ehAdmin",
                    usuario.getRole() == Role.ADMIN
            );
            adicionarOpcoesTecnicas(model);

            if (usuario.getRole() == Role.ADMIN) {

                model.addAttribute(
                        "unidades",
                        unidadeRepository.findAll()
                                .stream()
                                .filter(Unidade::isAtivo)
                                .toList()
                );
            }

            if (flange.getId() != null) {
                return "flange/alterar";
            }

            return "flange/cadastro";
        }

        Flange flangeExistente = null;

        if (flange.getId() != null) {
            flangeExistente = flangeRepository.findById(flange.getId()).orElse(null);

            if (flangeExistente == null) {
                return "redirect:/flange/listagem";
            }

            if (!flangeExistente.isAtivo()) {
                return "redirect:/flange/listagem?erro=arquivada";
            }

            if (usuario.getRole() != Role.ADMIN) {
                if (usuario.getUnidade() == null
                        || flangeExistente.getUnidade() == null
                        || !flangeExistente.getUnidade().getId()
                                .equals(usuario.getUnidade().getId())) {
                    return "redirect:/flange/listagem";
                }
            }
        }

        if (usuario.getRole() == Role.ADMIN) {

            if (unidadeId == null) {

                model.addAttribute(
                        "erro",
                        "Selecione uma unidade."
                );

                model.addAttribute(
                        "ehAdmin",
                        true
                );

                model.addAttribute(
                        "unidades",
                        unidadeRepository.findAll()
                                .stream()
                                .filter(Unidade::isAtivo)
                                .toList()
                );

                if (flange.getId() != null) {
                    return "flange/alterar";
                }

                return "flange/cadastro";
            }

            Unidade unidade =
                    unidadeRepository.findById(
                            unidadeId
                    ).orElse(null);

            if (unidade == null ||
                    !unidade.isAtivo()) {

                model.addAttribute(
                        "erro",
                        "Unidade inválida."
                );

                model.addAttribute(
                        "ehAdmin",
                        true
                );

                model.addAttribute(
                        "unidades",
                        unidadeRepository.findAll()
                                .stream()
                                .filter(Unidade::isAtivo)
                                .toList()
                );

                if (flange.getId() != null) {
                    return "flange/alterar";
                }

                return "flange/cadastro";
            }

            flange.setUnidade(unidade);
            // A localização da flange acompanha a localização oficial da unidade.
            flange.setLocalizacao(unidade.getLocalizacao());

        } else {

            if (usuario.getUnidade() == null) {

                model.addAttribute(
                        "erro",
                        "Sua conta ainda não possui uma unidade."
                );

                return "flange/cadastro";
            }

            flange.setUnidade(usuario.getUnidade());
            // Mantém o mesmo comportamento para USER, sem expor seleção de unidade.
            flange.setLocalizacao(usuario.getUnidade().getLocalizacao());
        }

        try {

            if (arquivoFoto != null && !arquivoFoto.isEmpty()) {
                flange.setFoto(fotoFlangeService.salvar(arquivoFoto));
            } else if (flangeExistente != null) {
                flange.setFoto(flangeExistente.getFoto());
            }

            if (flangeExistente != null) {
                flange.setStatus(flangeExistente.getStatus());
                flange.setAtivo(flangeExistente.isAtivo());
            } else {
                flange.setAtivo(true);
            }

        } catch (IOException | IllegalArgumentException e) {
            model.addAttribute("erro",
                    e.getMessage() == null
                            ? "Não foi possível salvar a foto da flange."
                            : e.getMessage());
            model.addAttribute("ehAdmin", usuario.getRole() == Role.ADMIN);

            if (usuario.getRole() == Role.ADMIN) {
                model.addAttribute(
                        "unidades",
                        unidadeRepository.findAll().stream()
                                .filter(Unidade::isAtivo)
                                .toList()
                );
            }

            return flange.getId() != null
                    ? "flange/alterar"
                    : "flange/cadastro";
        }

        boolean novo = flange.getId() == null;
        try {
            vinculos.salvar(flange, sensorGasId, confirmarInstalacao, vinculosOriginais);
        } catch (IllegalArgumentException | org.springframework.dao.ConcurrencyFailureException e) {
            if (novo) flange.setId(null);
            model.addAttribute("erro", e instanceof org.springframework.dao.ConcurrencyFailureException
                    ? "O vínculo foi alterado por outra operação. Confira as opções e tente novamente."
                    : e.getMessage());
            model.addAttribute("ehAdmin", true);
            model.addAttribute("unidades", unidadeRepository.findAll().stream().filter(Unidade::isAtivo).toList());
            prepararVinculos(model, flange.getId(), null);
            model.addAttribute("confirmarInstalacao", false);
            return novo ? "flange/cadastro" : "flange/alterar";
        }

        return "redirect:/flange/listagem?sucesso=" + (novo ? "cadastrada" : "atualizada");
    }

    @PostMapping("/flange/arquivar/{id}")
    public String arquivar(
            @PathVariable Long id,
            @RequestParam("motivo") String motivo,
            Authentication authentication) {

        Usuario usuario = usuarioRepository.findByEmail(authentication.getName()).orElseThrow();
        if (usuario.getRole() != Role.ADMIN) {
            return "redirect:/flange/listagem?erro=permissao";
        }

        Flange flange = flangeRepository.findById(id).orElse(null);
        if (flange == null || !flange.isAtivo()) {
            return "redirect:/flange/listagem?erro=nao_encontrada";
        }

        String justificativa = motivo == null ? "" : motivo.trim();
        if (justificativa.isBlank() || justificativa.length() > 500) {
            return "redirect:/flange/listagem?erro=motivo";
        }

        if (incidenteRepository.existsByFlange_IdAndDataHoraIsNotNullAndNormalizadoEmIsNull(id)) {
            return "redirect:/flange/listagem?erro=alarme";
        }

        flange.setAtivo(false);
        flange.setDesativadaEm(java.time.LocalDateTime.now());
        flange.setDesativadaPorEmail(usuario.getEmail());
        flange.setMotivoDesativacao(justificativa);
        flangeRepository.save(flange);

        return "redirect:/flange/listagem?sucesso=arquivada";
    }

    @PostMapping("/flange/restaurar/{id}")
    public String restaurar(
            @PathVariable Long id,
            Authentication authentication) {

        Usuario usuario = usuarioRepository.findByEmail(authentication.getName()).orElseThrow();
        if (usuario.getRole() != Role.ADMIN) {
            return "redirect:/flange/listagem?erro=permissao";
        }

        Flange flange = flangeRepository.findById(id).orElse(null);
        if (flange == null || flange.isAtivo()) {
            return "redirect:/flange/listagem?erro=nao_arquivada";
        }

        if (flange.getUnidade() == null || !flange.getUnidade().isAtivo()) {
            return "redirect:/flange/listagem?erro=unidade_inativa";
        }

        flange.setAtivo(true);
        // Mantém os metadados da última desativação como histórico.
        flangeRepository.save(flange);
        return "redirect:/flange/listagem?sucesso=restaurada";
    }

    private void prepararVinculos(Model model, Long flangeId, String selecao) {
        var opcoes = vinculos.opcoes(flangeId);
        var atuais = opcoes.stream().filter(VinculoSensorGasService.Opcao::vinculado).toList();
        model.addAttribute("opcoesSensoresGas", opcoes);
        model.addAttribute("haSensorSelecionavel", opcoes.stream().anyMatch(VinculoSensorGasService.Opcao::selecionavel));
        model.addAttribute("sensoresGasAtuais", atuais);
        model.addAttribute("vinculosOriginais", atuais.stream().map(o -> o.id().toString()).sorted().collect(java.util.stream.Collectors.joining(",")));
        model.addAttribute("sensorGasSelecionado", selecao != null ? selecao :
                atuais.size() > 1 ? "manter" : atuais.isEmpty() ? "" : atuais.getFirst().id().toString());
    }

    private void adicionarOpcoesTecnicas(Model model) {
        model.addAttribute("classesPressao", com.pbe.soda_caustica_flanges.model.ClassePressaoFlange.values());
        model.addAttribute("tiposFace", com.pbe.soda_caustica_flanges.model.TipoFaceFlange.values());
        model.addAttribute("materiaisFlange", com.pbe.soda_caustica_flanges.model.MaterialFlange.values());
        model.addAttribute("tiposJunta", com.pbe.soda_caustica_flanges.model.TipoJuntaFlange.values());
    }
}
