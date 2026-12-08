/* Avisos ADC globais: somente eventos persistidos da API autenticada. */
(function(){
    'use strict';
    const ativos=lista=>lista.filter(a=>a.situacao==='ATIVO');
    const visiveis=lista=>lista.filter(a=>a.situacao==='ATIVO'||(a.situacao==='PENDENTE_RECONHECIMENTO'&&!a.reconhecidoEm));
    const peso={EMERGENCIA:4,CRITICO:3,ADVERTENCIA:2,ATENCAO:1,SEM_COMUNICACAO:0};
    const grave=a=>(peso[a.gravidade]||0)>=3;
    const ordenar=lista=>[...lista].sort((a,b)=>(peso[b.gravidade]||0)-(peso[a.gravidade]||0)||String(b.horario||'').localeCompare(String(a.horario||'')));
    const nivel=lista=>ordenar(lista)[0]?.gravidade||'SEM_COMUNICACAO';
    const pendentes=(lista,mudos)=>ordenar(ativos(lista).filter(a=>(peso[a.gravidade]||0)>=2&&!mudos.has(a.chave)));
    const novosCriticos=lista=>visiveis(lista).filter(a=>grave(a)&&!a.reconhecidoEm);
    const requerReconhecimento=lista=>novosCriticos(lista).some(a=>a.eventoId!=null);
    const duracao=seg=>{if(seg==null||!Number.isFinite(seg))return 'Não disponível';const n=Math.max(0,Math.floor(seg));return Math.floor(n/3600)+'h '+String(Math.floor(n%3600/60)).padStart(2,'0')+'min '+String(n%60).padStart(2,'0')+'s';};
    if(typeof module!=='undefined'&&module.exports)module.exports={ativos,visiveis,nivel,pendentes,novosCriticos,requerReconhecimento,duracao,ordenar};
    if(typeof document==='undefined')return;
    document.addEventListener('DOMContentLoaded',()=>{
        const root=document.getElementById('fg-adc-global');if(!root)return;
        const $=id=>document.getElementById('fg-adc-'+id), dialog=$('dialog'),strip=$('strip'),confirmacao=$('confirm');
        let alvoConfirmacao=[],confirmando=false;const avisados=new Set();
        const date=v=>v?new Date(v).toLocaleString('pt-BR'):'Não registrado';
        const el=(tag,txt)=>{const n=document.createElement(tag);n.textContent=txt;return n;};
        let lista=[],mudos=new Set(),stale=false,busy=false,ctx=null,som=false,nodes=[],ultimaChave=null,recebidoEm=0,abrindoAudio=false,operacionalSonoro=false;
        const storageKey='fg-adc-session:'+root.dataset.conta;
        let preferenciaSom=true,emConsulta=new Set();
        // Permite apenas o atalho deliberado para a página exata. Consome uma vez;
        // recarregar a página volta a exigir ciência se ainda estiver pendente.
        const chaveAtalho=storageKey+':consulta';
        try{const nav=JSON.parse(sessionStorage.getItem(chaveAtalho)||'null');sessionStorage.removeItem(chaveAtalho);if(nav?.destino===location.pathname+location.hash&&Array.isArray(nav.chaves))emConsulta=new Set(nav.chaves);}catch(_){}
        try{const p=JSON.parse(sessionStorage.getItem(storageKey)||'{}');preferenciaSom=p.som!==false;mudos=new Set(Array.isArray(p.mudos)?p.mudos:[]);}catch(_){}
        function salvarPreferencias(){try{sessionStorage.setItem(storageKey,JSON.stringify({som:preferenciaSom,mudos:[...mudos]}));}catch(_){}}
        async function ativarPreferido(){
            if(!preferenciaSom||som||abrindoAudio)return;
            abrindoAudio=true;
            try{ctx=ctx||new(window.AudioContext||window.webkitAudioContext)();if(ctx.state!=='running')await ctx.resume();som=ctx.state==='running';status();tocar();}catch(_){status();}finally{abrindoAudio=false;}
        }
        const podeFechar=()=>!requerReconhecimento(lista);
        function confirmarFechamento(alvos=novosCriticos(lista)){
            if(!alvos.length){if(dialog.open)dialog.close();return;}
            alvoConfirmacao=alvos.filter(a=>a.eventoId!=null);if(!alvoConfirmacao.length||stale){$('feedback').textContent='Registro indisponível. Use os atalhos essenciais; não é possível confirmar ciência agora.';return;}
            $('confirm-feedback').textContent='';if(!confirmacao.open)confirmacao.showModal();
        }
        confirmacao.addEventListener('cancel',e=>{e.preventDefault();if(!confirmando)confirmacao.close();});
        confirmacao.querySelector('[data-adc-confirm-cancel]').addEventListener('click',()=>{if(!confirmando)confirmacao.close();});
        confirmacao.querySelector('[data-adc-confirm-ok]').addEventListener('click',async()=>{
            if(confirmando)return;confirmando=true;const ok=confirmacao.querySelector('[data-adc-confirm-ok]');ok.disabled=true;
            try{for(const a of alvoConfirmacao)await enviarAcao(a,'reconhecer');confirmacao.close();document.dispatchEvent(new Event('flangeguard:adc-reconhecido'));await consultar();}
            catch(_){$('confirm-feedback').textContent='Não foi possível confirmar todos os registros. Confira o estado atual e tente novamente.';await consultar();}
            finally{confirmando=false;ok.disabled=false;}
        });
        dialog.addEventListener('cancel',e=>{if(!podeFechar()){e.preventDefault();confirmarFechamento();}});
        function atualizarTempo(){for(const node of $('items').querySelectorAll('[data-adc-tempo]')){const a=lista.find(x=>x.chave===node.dataset.adcTempo);node.textContent='Tempo decorrido: '+duracao(a?.segundosDecorridos==null?null:a.segundosDecorridos+(stale?0:Math.max(0,(performance.now()-recebidoEm)/1000)));}}
        function stop(){for(const n of nodes){try{n.stop();}catch(_){}}nodes=[];ultimaChave=null;}
        function status(){
            const p=pendentes(lista,mudos),tem=ativos(lista).some(a=>(peso[a.gravidade]||0)>=2);
            const msg=stale?'Consulta indisponível · áudio pausado':!som?(preferenciaSom?'Som ADC aguardando permissão do navegador':'Som ADC desativado — ative para ouvir'):ctx?.state!=='running'?'Áudio bloqueado pelo navegador — ative novamente':!tem?'Som ADC ativado':!p.length?'Silenciado · alerta visual permanece':operacionalSonoro?'Som ADC em espera · alarme operacional prioritário':'Som ADC ativado · alerta ativo';
            document.querySelectorAll('[data-adc-audio]').forEach(b=>{b.textContent=som&&ctx?.state==='running'?'Desativar som ADC':'Ativar som ADC';b.setAttribute('aria-pressed',String(som&&ctx?.state==='running'));});
            document.querySelectorAll('[data-adc-mute]').forEach(b=>b.disabled=!som||!p.length||stale);
            document.querySelectorAll('[data-t-audio-status]').forEach(n=>n.textContent=msg);
            $('strip-note').textContent=msg+(emConsulta.size&&novosCriticos(lista).length?' · Reconhecimento pendente: abra o alerta.':'');
            $('freshness').textContent=stale?'Dados desatualizados: não é possível confirmar a condição atual.':msg;
        }
        function tocar(){
            const a=pendentes(lista,mudos).find(x=>x.gravidade!=='ADVERTENCIA'||!avisados.has(x.chave));if(stale||operacionalSonoro||!som||!ctx||ctx.state!=='running'||!a||document.hidden){stop();return;}
            if(ultimaChave!==a.chave)stop();if(nodes.length)return;ultimaChave=a.chave;
            if(a.gravidade==='ADVERTENCIA')avisados.add(a.chave);
            const tones=a.gravidade==='EMERGENCIA'?[620,820,620,820,620,820,620]:a.gravidade==='CRITICO'?[620,820,620]:[440];
            tones.forEach((f,i)=>{const o=ctx.createOscillator(),g=ctx.createGain(),start=ctx.currentTime+.025+i*.34;
                o.frequency.value=f;g.gain.setValueAtTime(0,start);g.gain.linearRampToValueAtTime(grave(a) ? .035 : .022,start+.025);g.gain.linearRampToValueAtTime(0,start+.26);
                o.connect(g);g.connect(ctx.destination);nodes.push(o);o.onended=()=>{nodes=nodes.filter(n=>n!==o);o.disconnect();g.disconnect();};
                o.start(start);o.stop(start+.28);
            });
        }
        async function enviarAcao(a,acao){
            const header=root.dataset.csrfHeader,token=root.dataset.csrf;if(!header||!token||!a.eventoId)throw Error('Sessão ou registro indisponível');
            const res=await fetch('/api/monitoramento/telemetria/alertas/'+encodeURIComponent(a.eventoId)+'/'+acao,{method:'POST',credentials:'same-origin',redirect:'error',headers:{[header]:token}});if(!res.ok)throw Error('Alerta indisponível');
        }
        async function reconhecer(a,b){
            if(grave(a)){confirmarFechamento();return;}
            if(!a.eventoId||stale)return;b.disabled=true;
            try{
                const header=root.dataset.csrfHeader,token=root.dataset.csrf;
                if(!header||!token)throw Error('Sessão indisponível');
                const res=await fetch('/api/monitoramento/telemetria/alertas/'+encodeURIComponent(a.eventoId)+'/reconhecer',{method:'POST',credentials:'same-origin',redirect:'error',headers:{[header]:token}});
                if(!res.ok)throw Error('Alerta indisponível');
                $('feedback').textContent='Ciência registrada. O alerta permanece ativo até mudar de faixa.';
                document.dispatchEvent(new Event('flangeguard:adc-reconhecido'));await consultar();
            }catch(_){$('feedback').textContent='Não foi possível reconhecer. Confira a conexão e o estado atual.';b.disabled=false;}
        }
        function render(){
            const aoVivo=ativos(lista),n=nivel(aoVivo),tem=lista.length>0,criticos=aoVivo.filter(grave).length;
            const pend=lista.filter(a=>a.situacao==='PENDENTE_RECONHECIMENTO').length;
            const soPendente=pend>0&&criticos===0;
            const nivelModal=soPendente?'RECONHECIMENTO':nivel(lista);
            if(!tem&&!stale&&confirmacao.open&&!confirmando)confirmacao.close();
            const emergencia=criticos>0&&!stale;
            document.documentElement.dataset.fgAdcEmergencia=String(emergencia);
            $('frame').hidden=!emergencia;
            $('critical-count').textContent=stale?'Estado desconhecido':criticos+' '+(criticos===1?'crítico ativo':'críticos ativos')+(pend?' · '+pend+' pendente(s)':'');
            $('subtitle').textContent=stale?'Último estado conhecido · consulta indisponível':emergencia?'Prioridade máxima · '+criticos+' '+(criticos===1?'condição crítica':'condições críticas')+' na área monitorada':soPendente?'Evento anterior registrado · reconhecimento pendente':tem?'Monitoramento ambiental · '+aoVivo.length+' aviso(s) ativo(s)':'Nenhum aviso ativo';
            const exige=requerReconhecimento(lista)&&!stale;
            $('level-counts').textContent=['EMERGENCIA','CRITICO','ADVERTENCIA','ATENCAO','SEM_COMUNICACAO'].map(g=>({EMERGENCIA:'Emergência',CRITICO:'Crítico',ADVERTENCIA:'Advertência',ATENCAO:'Atenção',SEM_COMUNICACAO:'Comunicação'}[g])+': '+aoVivo.filter(a=>a.gravidade===g).length).join(' · ')+(pend?' · '+pend+' aguardando reconhecimento':'');
            $('required').textContent=exige?'RECONHECIMENTO NECESSÁRIO — confirme ciência de cada alerta crítico. O reconhecimento não normaliza a leitura.':'';
            $('required').hidden=!exige;
            dialog.dataset.required=String(exige);
            dialog.querySelector('[data-adc-follow]').disabled=false;
            if(!exige&&dialog.dataset.inicial==='true'&&!stale){dialog.dataset.inicial='false';if(dialog.open)dialog.close();}
            strip.hidden=!tem&&!stale;
            strip.dataset.nivel=soPendente?'RECONHECIMENTO':n;dialog.dataset.nivel=nivelModal;strip.dataset.stale=String(stale);dialog.dataset.stale=String(stale);
            $('strip-title').textContent=stale?'Monitoramento ADC indisponível · último estado conhecido':soPendente?'OCORRÊNCIA REGISTRADA — AGUARDANDO RECONHECIMENTO':n==='EMERGENCIA'?'EMERGÊNCIA — ANORMALIDADE AMBIENTAL':n==='CRITICO'?'ALERTA CRÍTICO — ANORMALIDADE AMBIENTAL':n==='ADVERTENCIA'?'ADVERTÊNCIA — LEITURA ADC ELEVADA':n==='ATENCAO'?'ATENÇÃO — LEITURA ADC ELEVADA':'AVISO — SEM COMUNICAÇÃO';
            $('title').textContent=soPendente?'OCORRÊNCIA REGISTRADA — AGUARDANDO RECONHECIMENTO':n==='EMERGENCIA'?'EMERGÊNCIA — ANORMALIDADE AMBIENTAL':n==='CRITICO'?'ALERTA CRÍTICO — ANORMALIDADE AMBIENTAL':n==='ADVERTENCIA'?'ADVERTÊNCIA — LEITURA ADC ELEVADA':n==='ATENCAO'?'ATENÇÃO — ANORMALIDADE AMBIENTAL':'SEM COMUNICAÇÃO';
            document.querySelectorAll('.fg-adc-nav-count').forEach(e=>{e.hidden=!tem&&!stale;e.dataset.nivel=stale?'SEM_COMUNICACAO':soPendente?'RECONHECIMENTO':n;e.textContent=stale?'ADC ?':criticos>0?criticos+' CRÍT.':pend>0?pend+' PEND.':aoVivo.length+' ADC';e.closest('a')?.setAttribute('data-adc-nivel',tem&&!stale?n:'');});
            // Preservar foco e botões durante as consultas frequentes.
            const host=$('items'),existentes=new Map([...host.children].map(e=>[e.dataset.chave,e]));
            let posicao=0;
            for(const a of lista){
                let card=existentes.get(a.chave);
                if(!card){
                    card=document.createElement('article');card.className='fg-adc-item';card.dataset.chave=a.chave;
                    card.append(el('h3',''));
                    for(const classe of ['fg-adc-area','fg-adc-local','fg-adc-reading','fg-adc-limit','fg-adc-date','fg-adc-elapsed','fg-adc-state']){
                        const field=el('p','');field.className=classe;card.append(field);
                        if(classe==='fg-adc-elapsed')field.dataset.adcTempo=a.chave;
                    }
                    if(a.eventoId&&['EMERGENCIA','CRITICO','ADVERTENCIA','ATENCAO'].includes(a.gravidade)){
                        const btn=el('button',grave(a)?'Reconhecer emergência':'Reconhecer alerta');btn.type='button';btn.addEventListener('click',()=>reconhecer(a,btn));card.append(btn);
                    }
                    host.append(card);
                }
                if(host.children[posicao]!==card)host.insertBefore(card,host.children[posicao]||null);
                posicao++;
                existentes.delete(a.chave);card.dataset.nivel=a.situacao==='PENDENTE_RECONHECIMENTO'?'RECONHECIMENTO':a.gravidade;
                const c=card.children;
                c[0].textContent=a.codigo+(a.modelo?' · '+a.modelo:'')+' · '+({EMERGENCIA:'EMERGÊNCIA',ADVERTENCIA:'ADVERTÊNCIA',CRITICO:'CRÍTICO',ATENCAO:'ATENÇÃO',SEM_COMUNICACAO:'SEM COMUNICAÇÃO'}[a.gravidade]||a.gravidade);
                c[1].textContent='Flanges na área monitorada: '+a.flanges.map(f=>f.nome).join(', ');
                c[2].textContent='Localização cadastrada: '+a.flanges.map(f=>[f.unidade,f.localizacao].filter(Boolean).join(' / ')||'Não informada').filter((v,i,ar)=>ar.indexOf(v)===i).join('; ');
                c[3].textContent=(a.gravidade==='SEM_COMUNICACAO'?'Último valor conhecido: ':'Leitura atual: ')+(a.valor??'—')+' ADC · Última comunicação: '+date(a.ultimaComunicacao);
                c[4].textContent='Limite '+(a.gravidade==='EMERGENCIA'?'emergência':'crítico')+' atual: '+((a.gravidade==='EMERGENCIA'?a.limiteEmergencia:a.limiteCritico)??'—')+' ADC · Valor na identificação: '+(a.valorIdentificacao??'—')+' ADC';
                c[5].textContent='Identificado em: '+date(a.horario)+(a.ocorrenciaCodigo?' · Ocorrência '+a.ocorrenciaCodigo:'');
                c[7].textContent=stale?'Estado atual desconhecido · último registro disponível':a.situacao==='PENDENTE_RECONHECIMENTO'?'AGUARDANDO RECONHECIMENTO · '+a.descricao:a.reconhecidoEm?'EM ACOMPANHAMENTO · Reconhecido em '+date(a.reconhecidoEm):'NOVA OCORRÊNCIA · '+a.descricao;
                if(mudos.has(a.chave))c[7].textContent+=' · Alarme silenciado nesta aba';
                if(c[8]){c[8].disabled=Boolean(a.reconhecidoEm)||stale;c[8].textContent=a.reconhecidoEm?'Reconhecido':grave(a)?'Reconhecer emergência':'Reconhecer alerta';}
            }
            existentes.forEach(e=>e.remove());
            if(!tem&&!stale&&dialog.open)dialog.close();
            atualizarTempo();status();
        }
        function receber(valores){
            const novos=ordenar(visiveis(valores));const keys=new Set(novos.map(a=>a.chave));for(const k of avisados)if(!keys.has(k))avisados.delete(k);
            mudos=new Set([...mudos].filter(k=>keys.has(k)));
            const antes=new Set(lista.filter(grave).map(a=>a.chave));
            lista=novos;stale=false;recebidoEm=performance.now();
            emConsulta=new Set([...emConsulta].filter(k=>keys.has(k)));
            const exige=novosCriticos(lista).some(a=>a.eventoId!=null&&!emConsulta.has(a.chave));
            const novaCritica=lista.some(a=>grave(a)&&!antes.has(a.chave)&&!a.reconhecidoEm&&!emConsulta.has(a.chave));
            if(exige&&dialog.open)dialog.dataset.inicial='true';
            // Uma ocorrência ainda não reconhecida reaparece ao navegar/recarregar.
            // Sem evento persistido não há como reconhecer: o aviso continua visível.
            if(novaCritica&&confirmacao.open&&!confirmando)confirmacao.close();
            render();
            if((exige||novaCritica)&&!document.hidden&&!dialog.open){
                dialog.dataset.inicial=String(exige);dialog.showModal();
            }
            salvarPreferencias();tocar();
        }
        function falha(){stale=true;stop();render();}
        async function consultar(){
            if(busy||document.hidden)return;busy=true;
            try{const res=await fetch('/api/monitoramento/telemetria/alertas-ativos',{credentials:'same-origin',cache:'no-store',redirect:'error',headers:{Accept:'application/json'}});
                if(!res.ok)throw Error('consulta');const dados=await res.json();if(!Array.isArray(dados))throw Error('resposta');receber(dados);
            }catch(_){falha();}finally{busy=false;}
        }
        document.addEventListener('pointerdown',e=>{if(!e.target.closest('[data-adc-audio]'))ativarPreferido();});
        document.addEventListener('keydown',()=>ativarPreferido());
        document.addEventListener('click',async e=>{
            const nav=e.target.closest('[data-adc-navigate]');
            if(nav){
                const dest=new URL(nav.href,location.href);
                if(dest.origin===location.origin){
                    emConsulta=new Set(novosCriticos(lista).map(a=>a.chave));
                    if(dest.pathname!==location.pathname){try{sessionStorage.setItem(chaveAtalho,JSON.stringify({destino:dest.pathname+dest.hash,chaves:[...emConsulta]}));}catch(_){}}
                    if(dialog.open){dialog.dataset.inicial='false';dialog.close();}
                }
                return;
            }
            const btn=e.target.closest('[data-adc-audio],[data-adc-mute],[data-adc-open],[data-adc-follow]');if(!btn)return;
            if(btn.hasAttribute('data-adc-audio')){
                try{if(!som||ctx?.state!=='running'){ctx=ctx||new(window.AudioContext||window.webkitAudioContext)();await ctx.resume();som=ctx.state==='running';}else{som=false;stop();}preferenciaSom=som;}catch(_){som=false;preferenciaSom=false;}
                salvarPreferencias();status();tocar();
            }else if(btn.hasAttribute('data-adc-mute')){const alvos=pendentes(lista,mudos);alvos.forEach(a=>mudos.add(a.chave));salvarPreferencias();stop();render();
                try{for(const a of alvos.filter(x=>x.eventoId))await enviarAcao(a,'silenciar');}catch(_){$('feedback').textContent='Som local silenciado; não foi possível registrar todos os silenciamentos.';}}
            else if(btn.hasAttribute('data-adc-open')){emConsulta.clear();if(!dialog.open){dialog.dataset.inicial=String(!podeFechar());dialog.showModal();}}
            else if(dialog.open){if(podeFechar())dialog.close();else confirmarFechamento();}
        });
        document.addEventListener('flangeguard:operacional-sonoro',e=>{operacionalSonoro=Boolean(e.detail.ativo);if(operacionalSonoro)stop();status();});
        // Uma única fonte para a experiência global. O painel consulta histórico separadamente.
        consultar();setInterval(consultar,3000);
        status();setInterval(tocar,2400);setInterval(atualizarTempo,1000);
        document.addEventListener('visibilitychange',()=>{if(document.hidden)stop();else consultar();});
        window.addEventListener('pagehide',stop);
    });
})();
