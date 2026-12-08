package com.pbe.soda_caustica_flanges.service;

import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class AutorizacaoSerialService {
    private final UsuarioRepository usuarios;
    private final SensorRepository sensores;
    private final SensorService credenciais;
    public AutorizacaoSerialService(UsuarioRepository usuarios,SensorRepository sensores,SensorService credenciais){
        this.usuarios=usuarios;this.sensores=sensores;this.credenciais=credenciais;
    }
    public record Opcao(Long id,String codigo,String nome,List<String> flanges,boolean disponivel,String motivo){}
    public record Permissao(Long id,String codigo,String credencial){}
    @Transactional(readOnly=true)
    public boolean administradorAtivo(String email){
        return email!=null&&usuarios.findByEmail(email).filter(u->u.isAtivo()&&u.getRole()==Role.ADMIN).isPresent();
    }
    private static boolean elegivel(Sensor s){
        return s.isVinculoGerenciavel()&&!s.isArquivado()&&s.getStatus()==StatusSensor.INSTALADO&&s.temFlangeAtiva();
    }
    private static String motivo(Sensor s){
        if(!s.isVinculoGerenciavel())return "Tipo incompatível com telemetria ADC";
        if(s.isArquivado())return "Sensor arquivado";
        if(s.getFlangesVinculadas().isEmpty())return "Vincule o sensor a uma flange";
        if(!s.temFlangeAtiva())return "Vincule a uma flange de unidade ativa";
        if(s.getStatus()!=StatusSensor.INSTALADO)return "Instalação cadastral: "+s.getStatus().getDescricao();
        return "Disponível";
    }
    @Transactional(readOnly=true)
    public List<Opcao> opcoes(String email){
        if(!administradorAtivo(email))throw new IllegalArgumentException("Acesso restrito.");
        return sensores.findAllByOrderByCodigoIdentificacaoAsc().stream().filter(s->!s.isArquivado()&&s.isVinculoGerenciavel())
            .map(s->new Opcao(s.getId(),s.getCodigoIdentificacao(),s.getNomeSensor(),s.getFlangesVinculadas().stream().filter(f->f.isAtivo()&&f.getUnidade()!=null&&f.getUnidade().isAtivo()).map(Flange::getNomeFlange).toList(),elegivel(s),motivo(s))).toList();
    }
    @Transactional
    public Permissao autorizar(String email,Long id){
        if(!administradorAtivo(email))throw new IllegalArgumentException("Acesso restrito.");
        Sensor s=sensores.findParaAlterar(id).orElseThrow(()->new IllegalArgumentException("Sensor indisponível."));
        if(!elegivel(s))throw new IllegalArgumentException("Associe o sensor a uma flange ativa.");
        // Inicializa apenas credenciais ausentes. Não altera credenciais HTTP existentes.
        if(s.getTokenHardwareHash()==null||s.getTokenHardwareGeradoEm()==null)credenciais.gerarTokenHardware(id);
        return new Permissao(id,s.getCodigoIdentificacao(),s.getTokenHardwareHash());
    }
}
