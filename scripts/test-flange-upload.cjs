const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const {validarFotoFlange, configurarUploadFlange} = require('../src/main/resources/static/flange-form.js');

const limite = 2 * 1024 * 1024;
const foto = (size, name='flange.jpg', type='image/jpeg') => ({name,type,size});

test('foto opcional, limite inclusivo e formatos permitidos', () => {
    assert.equal(validarFotoFlange(undefined, limite), '');
    assert.equal(validarFotoFlange(foto(limite), limite), '');
    assert.equal(validarFotoFlange(foto(100, 'FLANGE.PNG', 'image/png'), limite), '');
    assert.match(validarFotoFlange(foto(limite + 1), limite), /2 MB/);
    assert.match(validarFotoFlange(foto(10,'flange.webp','image/webp'), limite), /JPEG ou PNG/);
    assert.match(validarFotoFlange(foto(0), limite), /vazio/);
});

test('arquivo acima do limite impede envio; remover seleção permite salvar', () => {
    const handlers = {};
    let selected = [];
    let mensagem = '';
    const input = {
        dataset:{maxBytes:String(limite)},
        get files(){return selected;},
        set value(v){if(v==='') selected=[];},
        setCustomValidity(v){mensagem=v;},
        setAttribute(){},
        addEventListener(n,fn){handlers[n]=fn;},
        reportValidity(){},
        form:{addEventListener(n,fn){handlers[n]=fn;}}
    };
    const aviso = {textContent:'',classList:{toggle(){}}};
    const limpar = {hidden:true, addEventListener(n,fn){handlers[n]=fn;}};
    configurarUploadFlange({getElementById(id){return {arquivoFoto:input,fotoAviso:aviso,limparFoto:limpar}[id];}});
    assert.equal(input.form.enctype,'application/x-www-form-urlencoded');
    assert.equal(input.disabled,false);
    selected=[foto(limite+1)];
    handlers.change();
    assert.match(mensagem,/2 MB/);
    assert.equal(limpar.hidden,false);
    assert.equal(input.form.enctype,'multipart/form-data');
    let bloqueado=false;
    handlers.submit({preventDefault(){bloqueado=true;}});
    assert.equal(bloqueado,true);
    handlers.click();
    assert.equal(mensagem,'');
    assert.equal(limpar.hidden,true);
    assert.equal(input.form.enctype,'application/x-www-form-urlencoded');
    bloqueado=false;
    handlers.submit({preventDefault(){bloqueado=true;}});
    assert.equal(bloqueado,false);
    assert.equal(input.form.enctype,'application/x-www-form-urlencoded');
    selected=[foto(1024)];
    handlers.change();
    handlers.submit({preventDefault(){assert.fail('Foto válida não deve bloquear o envio');}});
    assert.equal(input.form.enctype,'multipart/form-data');
});


test('cadastro e alteração enviam texto por padrão, mesmo sem JavaScript', () => {
    for (const pagina of ['cadastro', 'alterar']) {
        const html = fs.readFileSync(path.join(__dirname,'../src/main/resources/templates/flange', pagina+'.html'),'utf8');
        const form = html.match(/<form\b[^>]*>/i)?.[0];
        assert.match(form, /enctype="application\/x-www-form-urlencoded"/);
        assert.doesNotMatch(form, /multipart\/form-data/);
        const upload = html.match(/<input\b[^>]*id="arquivoFoto"[^>]*>/i)?.[0];
        assert.match(upload, /\bdisabled\b/);
    }
});
