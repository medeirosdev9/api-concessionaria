// Operações sobre a API, fluxo do usuário virtual, preparação e limpeza dos dados.

import http from 'k6/http';
import exec from 'k6/execution';
import { check, sleep } from 'k6';
import { Counter, Trend } from 'k6/metrics';

import {
  QTD_REQUISICOES_AQUECIMENTO,
  QTD_VEICULOS_INICIAIS,
  TEMPO_DE_PAUSA,
  TIMEOUT_REQUISICAO,
  URL_VEICULOS,
} from './config.js';
import {
  PREFIXO_CARGA,
  placaDaIteracao,
  placaInicial,
  statusInicial,
  veiculoFicticio,
} from './dados.js';

const CABECALHOS_JSON = { 'Content-Type': 'application/json' };

// Nomes estáveis por endpoint: o ID dinâmico não entra nas tags (evita alta cardinalidade).
const ROTA_COLECAO = 'GET /api/veiculos';
const ROTA_ITEM = '/api/veiculos/{id}';

// Latência por operação (somente carga principal; a preparação não é registrada aqui).
const duracao = {
  cadastrar: new Trend('duracao_cadastrar', true),
  listar: new Trend('duracao_listar', true),
  buscar: new Trend('duracao_buscar', true),
  buscar_inicial: new Trend('duracao_buscar_inicial', true),
  atualizar: new Trend('duracao_atualizar', true),
  excluir: new Trend('duracao_excluir', true),
};

/** Respostas HTTP com status inesperado (falha HTTP), por operação. */
const falhasHttp = new Counter('falhas_http');
/** Respostas com o status esperado, mas conteúdo incorreto (falha funcional), por operação. */
const falhasFuncionais = new Counter('falhas_funcionais');
/** Iterações interrompidas porque o cadastro falhou (as demais operações não são enviadas). */
const fluxosInterrompidos = new Counter('fluxos_interrompidos');
/** Iterações em que todas as operações tiveram sucesso. */
const fluxosCompletos = new Counter('fluxos_completos');

// Limita os logs de falha por VU, evitando poluir a saída durante a carga.
const MAX_LOGS_POR_VU = 3;
let logsEmitidos = 0;

function registrarFalha(operacao, res, tipo) {
  if (tipo === 'http') {
    falhasHttp.add(1, { operacao });
  } else {
    falhasFuncionais.add(1, { operacao });
  }
  if (logsEmitidos < MAX_LOGS_POR_VU) {
    logsEmitidos += 1;
    const status = res.status === 0 ? `erro de rede (${res.error_code})` : `HTTP ${res.status}`;
    console.warn(`[VU ${exec.vu.idInTest}] falha ${tipo} em ${operacao}: ${status}`);
  }
}

function corpoJson(res) {
  try {
    return res.json();
  } catch (e) {
    return null;
  }
}

function parametros(nome, operacao) {
  return { headers: CABECALHOS_JSON, timeout: TIMEOUT_REQUISICAO, tags: { name: nome, operacao } };
}

/**
 * Avalia uma resposta: o status esperado é verificado separadamente das verificações de
 * conteúdo, permitindo distinguir falhas HTTP de falhas funcionais.
 */
function avaliar(operacao, res, statusEsperado, verificacoesDeConteudo) {
  duracao[operacao].add(res.timings.duration);
  const statusOk = check(res, { [`${operacao}: status ${statusEsperado}`]: (r) => r.status === statusEsperado }, {
    operacao,
  });
  if (!statusOk) {
    registrarFalha(operacao, res, 'http');
    return false;
  }
  const conteudoOk = check(res, verificacoesDeConteudo, { operacao });
  if (!conteudoOk) {
    registrarFalha(operacao, res, 'funcional');
  }
  return conteudoOk;
}

/** POST /api/veiculos — retorna o ID criado ou null em caso de falha. */
export function cadastrar(veiculo) {
  const res = http.post(URL_VEICULOS, JSON.stringify(veiculo), parametros('POST /api/veiculos', 'cadastrar'));
  const corpo = corpoJson(res);
  const ok = avaliar('cadastrar', res, 201, {
    'cadastrar: ID válido': () => corpo !== null && Number.isInteger(corpo.id) && corpo.id > 0,
    'cadastrar: cabeçalho Location': (r) =>
      corpo !== null && typeof r.headers.Location === 'string' && r.headers.Location.endsWith(`/api/veiculos/${corpo.id}`),
    'cadastrar: placa gravada': () => corpo !== null && corpo.placa === veiculo.placa,
  });
  return ok ? corpo.id : null;
}

/** GET /api/veiculos */
export function listar(minimoEsperado) {
  const res = http.get(URL_VEICULOS, parametros(ROTA_COLECAO, 'listar'));
  const corpo = corpoJson(res);
  return avaliar('listar', res, 200, {
    'listar: lista válida': () => Array.isArray(corpo) && corpo.length >= minimoEsperado,
  });
}

/** GET /api/veiculos/{id} */
export function buscar(id, placaEsperada, operacao = 'buscar') {
  const res = http.get(`${URL_VEICULOS}/${id}`, parametros(`GET ${ROTA_ITEM}`, operacao));
  const corpo = corpoJson(res);
  return avaliar(operacao, res, 200, {
    [`${operacao}: veículo esperado`]: () => corpo !== null && corpo.id === id && corpo.placa === placaEsperada,
  });
}

/** PUT /api/veiculos/{id} */
export function atualizar(id, veiculo) {
  const res = http.put(`${URL_VEICULOS}/${id}`, JSON.stringify(veiculo), parametros(`PUT ${ROTA_ITEM}`, 'atualizar'));
  const corpo = corpoJson(res);
  return avaliar('atualizar', res, 200, {
    'atualizar: dados atualizados': () =>
      corpo !== null &&
      corpo.id === id &&
      corpo.status === veiculo.status &&
      corpo.quilometragem === veiculo.quilometragem &&
      corpo.cor === veiculo.cor,
  });
}

/** DELETE /api/veiculos/{id} */
export function excluir(id) {
  const res = http.del(`${URL_VEICULOS}/${id}`, null, parametros(`DELETE ${ROTA_ITEM}`, 'excluir'));
  return avaliar('excluir', res, 204, {
    'excluir: sem corpo': (r) => !r.body || r.body.length === 0,
  });
}

/**
 * Fluxo de uma iteração de um usuário virtual (6 requisições):
 * cadastra o próprio veículo, lista o estoque, consulta o próprio veículo, consulta um
 * veículo inicial (somente leitura), atualiza o próprio veículo e o exclui.
 * O VU só altera e exclui o registro que ele mesmo criou nesta iteração.
 */
export function fluxoDoUsuario(dados) {
  const iteracao = exec.vu.iterationInInstance;
  const placa = placaDaIteracao(exec.vu.idInTest, iteracao);
  const veiculo = veiculoFicticio(placa, iteracao);

  const id = cadastrar(veiculo);
  if (id === null) {
    // Sem ID válido, as demais operações seriam requisições inválidas em sequência.
    fluxosInterrompidos.add(1);
    sleep(TEMPO_DE_PAUSA);
    return;
  }

  let sucesso = listar(dados.iniciais.length);
  sucesso = buscar(id, placa) && sucesso;

  const inicial = dados.iniciais[Math.floor(Math.random() * dados.iniciais.length)];
  sucesso = buscar(inicial.id, inicial.placa, 'buscar_inicial') && sucesso;

  const alterado = { ...veiculo, status: 'RESERVADO', cor: 'Grafite', quilometragem: veiculo.quilometragem + 150 };
  sucesso = atualizar(id, alterado) && sucesso;

  // A exclusão é sempre tentada, mesmo após falhas anteriores, para não acumular registros.
  sucesso = excluir(id) && sucesso;

  if (sucesso) {
    fluxosCompletos.add(1);
  }
  sleep(TEMPO_DE_PAUSA);
}

// ---------------------------------------------------------------------------------------------
// Preparação (setup) e limpeza (teardown): requisições marcadas com fase=preparacao/limpeza,
// fora das métricas usadas nos thresholds e nas comparações.
// ---------------------------------------------------------------------------------------------

function requisicaoDeApoio(fase, metodo, url, corpo) {
  const res = http.request(metodo, url, corpo ? JSON.stringify(corpo) : null, {
    headers: CABECALHOS_JSON,
    timeout: TIMEOUT_REQUISICAO,
    tags: { fase, name: `${fase}: ${metodo}`, operacao: fase },
  });
  return res;
}

/**
 * Prepara um estado inicial conhecido e idêntico para os três testes: exige banco vazio
 * (API recém-iniciada), cadastra os veículos iniciais e executa um aquecimento fixo.
 */
export function prepararDados() {
  const inicial = requisicaoDeApoio('preparacao', 'GET', URL_VEICULOS);
  if (inicial.status !== 200) {
    throw new Error(`API indisponível em ${URL_VEICULOS} (status ${inicial.status}). Inicie a API antes do teste.`);
  }
  const existentes = corpoJson(inicial);
  if (!Array.isArray(existentes) || existentes.length !== 0) {
    throw new Error(
      'O banco precisa estar vazio para garantir a mesma quantidade inicial de veículos em todos os testes. ' +
        'Reinicie a API (H2 em memória) e execute novamente.',
    );
  }

  const iniciais = [];
  for (let i = 0; i < QTD_VEICULOS_INICIAIS; i++) {
    const veiculo = { ...veiculoFicticio(placaInicial(i), i), status: statusInicial(i) };
    const res = requisicaoDeApoio('preparacao', 'POST', URL_VEICULOS, veiculo);
    const corpo = corpoJson(res);
    if (res.status !== 201 || corpo === null) {
      throw new Error(`Falha ao cadastrar veículo inicial ${veiculo.placa}: status ${res.status}`);
    }
    iniciais.push({ id: corpo.id, placa: corpo.placa });
  }

  // Aquecimento: mesma quantidade e tipo de requisições em todos os testes.
  for (let i = 0; i < QTD_REQUISICOES_AQUECIMENTO / 2; i++) {
    requisicaoDeApoio('preparacao', 'GET', URL_VEICULOS);
    requisicaoDeApoio('preparacao', 'GET', `${URL_VEICULOS}/${iniciais[i % iniciais.length].id}`);
  }

  console.log(`Preparação concluída: ${iniciais.length} veículos iniciais e ${QTD_REQUISICOES_AQUECIMENTO} requisições de aquecimento.`);
  return { iniciais };
}

/**
 * Remove os veículos iniciais e eventuais veículos de carga remanescentes (prefixo K), por
 * exemplo de iterações interrompidas. Ao final, informa quantos registros restaram.
 */
export function limparDados(dados) {
  let removidos = 0;
  for (const veiculo of dados.iniciais) {
    if (requisicaoDeApoio('limpeza', 'DELETE', `${URL_VEICULOS}/${veiculo.id}`).status === 204) {
      removidos += 1;
    }
  }

  const lista = corpoJson(requisicaoDeApoio('limpeza', 'GET', URL_VEICULOS)) || [];
  const remanescentesDeCarga = lista.filter((v) => typeof v.placa === 'string' && v.placa.startsWith(PREFIXO_CARGA));
  for (const veiculo of remanescentesDeCarga) {
    requisicaoDeApoio('limpeza', 'DELETE', `${URL_VEICULOS}/${veiculo.id}`);
  }

  const restantes = (corpoJson(requisicaoDeApoio('limpeza', 'GET', URL_VEICULOS)) || []).length;
  console.log(
    `Limpeza concluída: ${removidos}/${dados.iniciais.length} veículos iniciais removidos, ` +
      `${remanescentesDeCarga.length} remanescentes da carga removidos, ${restantes} registros restantes.`,
  );
}
