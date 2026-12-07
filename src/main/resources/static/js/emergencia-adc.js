/* Avisos ADC globais: somente eventos persistidos da API autenticada. */
(function(){
    'use strict';
    const ativos=lista=>lista.filter(a=>a.situacao==='ATIVO');
    const nivel=lista=>lista.some(a=>a.gravidade==='CRITICO')?'CRITICO':lista.some(a=>a.gravidade==='ATENCAO')?'ATENCAO':'SEM_COMUNICACAO';
    const pendentes=(lista,mudos)=>lista.filter(a=>['CRITICO','ATENCAO'].includes(a.gravidade)&&!mudos.has(a.chave)).sort((a,b)=>Number(b.gravidade==='CRITICO')-Number(a.gravidade==='CRITICO'));
    const novosCriticos=(lista,vistos)=>lista.filter(a=>a.gravidade==='CRITICO'&&!a.reconhecidoEm&&!vistos.has(a.chave));
    if(typeof module!=='undefined'&&module.exports)module.exports={ativos,nivel,pendentes,novosCriticos};
    if(typeof document==='undefined')return;
    document.addEventListener('DOMContentLoaded',()=>{
        const root=document.getElementById('fg-adc-global');if(!root)return;
        const $=id=>document.getElementById('fg-adc-'+id), dialog=$('dialog'),strip=$('strip');
        const date=v=>v?new Date(v).toLocaleString('pt-BR'):'Não registrado';
        const el=(tag,txt)=>{const n=document.createElement(tag);n.textContent=txt;return n;};
        let lista=[],mudos=new Set(),vistos=new Set(),stale=false,busy=false,ctx=null,som=false,nodes=[],ultimaChave=null;
        const storageKey='fg-adc-session:'+root.dataset.conta;
        let preferenciaSom=false;
        try{const p=JSON.parse(sessionStorage.getItem(storageKey)||'{}');preferenciaSom=p.som===true;mudos=new Set(Array.isArray(p.mudos)?p.mudos:[]);vistos=new Set(Array.isArray(p.vistos)?p.vistos:[]);}catch(_){}
        function salvarPreferencias(){try{sessionStorage.setItem(storageKey,JSON.stringify({som:preferenciaSom,mudos:[...mudos],vistos:[...vistos]}));}catch(_){}}
        async function ativarPreferido(){
            if(!preferenciaSom||som)return;
            try{ctx=ctx||new(window.AudioContext||window.webkitAudioContext)();if(ctx.state!=='running')await ctx.resume();som=ctx.state==='running';status();tocar();}catch(_){status();}
        }
        const panel=Boolean(document.querySelector('[data-telemetria-panel]'));
        function stop(){for(const n of nodes){try{n.stop();}catch(_){}}nodes=[];ultimaChave=null;}
        function status(){
            const p=pendentes(lista,mudos),tem=lista.some(a=>['CRITICO','ATENCAO'].includes(a.gravidade));
            const msg=stale?'Consulta indisponível · áudio pausado':!som?(preferenciaSom?'Som ADC aguardando permissão do navegador':'Som ADC desativado — ative para ouvir'):ctx?.state!=='running'?'Áudio bloqueado pelo navegador — ative novamente':!tem?'Som ADC ativado':!p.length?'Silenciado · alerta visual permanece':'Som ADC ativado · alerta ativo';
            document.querySelectorAll('[data-adc-audio]').forEach(b=>{b.textContent=som&&ctx?.state==='running'?'Desativar som ADC':'Ativar som ADC';b.setAttribute('aria-pressed',String(som&&ctx?.state==='running'));});
            document.querySelectorAll('[data-adc-mute]').forEach(b=>b.disabled=!som||!p.length||stale);
            document.querySelectorAll('[data-t-audio-status]').forEach(n=>n.textContent=msg);
            $('strip-note').textContent=msg;
            $('freshness').textContent=stale?'Dados desatualizados: não é possível confirmar a condição atual.':msg;
        }
        function tocar(){
            const a=pendentes(lista,mudos)[0];if(stale||!som||!ctx||ctx.state!=='running'||!a||document.hidden){stop();return;}
            if(ultimaChave!==a.chave)stop();if(nodes.length)return;ultimaChave=a.chave;
            const tones=a.gravidade==='CRITICO'?[620,820,620]:[440];
            tones.forEach((f,i)=>{const o=ctx.createOscillator(),g=ctx.createGain(),start=ctx.currentTime+i*.32;
                o.frequency.value=f;g.gain.setValueAtTime(.022,start);g.gain.exponentialRampToValueAtTime(.001,start+.23);
                o.connect(g);g.connect(ctx.destination);nodes.push(o);o.onended=()=>{nodes=nodes.filter(n=>n!==o);o.disconnect();g.disconnect();};
                o.start(start);o.stop(start+.25);
            });
        }
        async function reconhecer(a,b){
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
            const n=nivel(lista),tem=lista.length>0;
            strip.hidden=!tem&&!stale;
            strip.dataset.nivel=n;dialog.dataset.nivel=n;strip.dataset.stale=String(stale);dialog.dataset.stale=String(stale);
            $('strip-title').textContent=stale?'Monitoramento ADC indisponível · último estado conhecido':n==='CRITICO'?'ALERTA CRÍTICO — ANORMALIDADE AMBIENTAL':n==='ATENCAO'?'ATENÇÃO — LEITURA ADC ELEVADA':'AVISO — SEM COMUNICAÇÃO';
            $('title').textContent=n==='CRITICO'?'ALERTA CRÍTICO — ANORMALIDADE AMBIENTAL':n==='ATENCAO'?'ATENÇÃO — ANORMALIDADE AMBIENTAL':'SEM COMUNICAÇÃO';
            document.querySelectorAll('.fg-adc-nav-count').forEach(e=>{e.hidden=!tem&&!stale;e.dataset.nivel=stale?'SEM_COMUNICACAO':n;e.textContent=stale?'ADC ?':lista.length+' ADC';e.closest('a')?.setAttribute('data-adc-nivel',tem&&!stale?n:'');});
            // Preservar foco e botões durante as consultas frequentes.
            const host=$('items'),existentes=new Map([...host.children].map(e=>[e.dataset.chave,e]));
            for(const a of lista){
                let card=existentes.get(a.chave);
                if(!card){
                    card=document.createElement('article');card.className='fg-adc-item';card.dataset.chave=a.chave;
                    for(const tag of ['h3','p','p','p','p','p'])card.append(el(tag,''));
                    if(a.eventoId&&['CRITICO','ATENCAO'].includes(a.gravidade)){
                        const btn=el('button','Reconhecer alerta');btn.type='button';btn.addEventListener('click',()=>reconhecer(a,btn));card.append(btn);
                    }
                    host.append(card);
                }
                existentes.delete(a.chave);card.dataset.nivel=a.gravidade;
                const c=card.children;
                c[0].textContent=a.codigo+' · '+({CRITICO:'CRÍTICO',ATENCAO:'ATENÇÃO',SEM_COMUNICACAO:'SEM COMUNICAÇÃO'}[a.gravidade]||a.gravidade);
                c[1].textContent='Flanges na área monitorada: '+a.flanges.map(f=>f.nome).join(', ');
                c[2].textContent='Localização cadastrada: '+a.flanges.map(f=>[f.unidade,f.localizacao].filter(Boolean).join(' / ')||'Não informada').filter((v,i,ar)=>ar.indexOf(v)===i).join('; ');
                c[3].textContent=(a.gravidade==='SEM_COMUNICACAO'?'Último valor conhecido: ':'Leitura atual: ')+(a.valor??'—')+' ADC · Última comunicação: '+date(a.ultimaComunicacao);
                c[4].textContent='Identificado em: '+date(a.horario);
                c[5].textContent=a.reconhecidoEm?'Reconhecido em '+date(a.reconhecidoEm)+' · condição ainda ativa':a.descricao;
                if(c[6]){c[6].disabled=Boolean(a.reconhecidoEm)||stale;c[6].textContent=a.reconhecidoEm?'Reconhecido':'Reconhecer alerta';}
            }
            existentes.forEach(e=>e.remove());
            if(!tem&&!stale&&dialog.open)dialog.close();
            status();
        }
        function receber(valores){
            const novos=ativos(valores);const keys=new Set(novos.map(a=>a.chave));
            mudos=new Set([...mudos].filter(k=>keys.has(k)));vistos=new Set([...vistos].filter(k=>keys.has(k)));
            const abrir=novosCriticos(novos,vistos).length>0;lista=novos;stale=false;
            render();if(abrir&&!document.hidden){if(!dialog.open)dialog.showModal();lista.filter(a=>a.gravidade==='CRITICO').forEach(a=>vistos.add(a.chave));}salvarPreferencias();tocar();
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
            if(e.target.closest('[data-adc-navigate]')){if(dialog.open)dialog.close();return;}
            const btn=e.target.closest('[data-adc-audio],[data-adc-mute],[data-adc-open],[data-adc-follow]');if(!btn)return;
            if(btn.hasAttribute('data-adc-audio')){
                try{if(!som||ctx?.state!=='running'){ctx=ctx||new(window.AudioContext||window.webkitAudioContext)();await ctx.resume();som=ctx.state==='running';}else{som=false;stop();}preferenciaSom=som;}catch(_){som=false;preferenciaSom=false;}
                salvarPreferencias();status();tocar();
            }else if(btn.hasAttribute('data-adc-mute')){lista.forEach(a=>mudos.add(a.chave));salvarPreferencias();stop();status();}
            else if(btn.hasAttribute('data-adc-open')){if(!dialog.open)dialog.showModal();}
            else if(dialog.open)dialog.close();
        });
        document.addEventListener('flangeguard:telemetria-atualizada',e=>{if(e.detail.indisponivel)falha();else if(Array.isArray(e.detail.alertas))receber(e.detail.alertas);});
        // Dashboard e Alertas já fazem a consulta a cada 3 s; as demais páginas usam o resumo.
        if(!panel){consultar();setInterval(consultar,3000);}
        else setTimeout(()=>{if(!lista.length&&!stale)consultar();},4000);
        status();ativarPreferido();setInterval(tocar,2600);
        document.addEventListener('visibilitychange',()=>{if(document.hidden)stop();else consultar();});
        window.addEventListener('pagehide',stop);
    });
})();
