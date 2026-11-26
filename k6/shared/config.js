// Configuração comum aos três testes de carga.

/**
 * Proteção contra execução acidental fora da máquina local: somente http://localhost,
 * http://127.0.0.1 ou http://[::1] (com porta opcional) são aceitos. Qualquer outro endereço,
 * inclusive com caminho, credenciais ou subdomínios (ex.: localhost.exemplo.com), aborta o teste
 * ainda na inicialização, antes de qualquer requisição.
 */
const PADRAO_ALVO_LOCAL = /^http:\/\/(localhost|127\.0\.0\.1|\[::1\])(:\d{1,5})?\/?$/;

function validarAlvoLocal(url) {
  if (!PADRAO_ALVO_LOCAL.test(url)) {
    throw new Error(
      `BASE_URL "${url}" não permitida. Os testes de carga só podem ser executados contra a API local ` +
        '(http://localhost:PORTA ou http://127.0.0.1:PORTA).',
    );
  }
  return url.replace(/\/$/, '');
}

export const BASE_URL = validarAlvoLocal(__ENV.BASE_URL || 'http://127.0.0.1:8080');
export const URL_VEICULOS = `${BASE_URL}/api/veiculos`;

/** Pausa (segundos) entre iterações, simulando o tempo de reflexão do usuário. Igual nos três testes. */
export const TEMPO_DE_PAUSA = 1;

/** Quantidade de veículos cadastrados na preparação, idêntica nos três testes. */
export const QTD_VEICULOS_INICIAIS = 50;

/** Requisições de aquecimento (GET) executadas na preparação, idênticas nos três testes. */
export const QTD_REQUISICOES_AQUECIMENTO = 40;

/** Tempo máximo de espera por resposta; evita requisições presas por até 60 s (padrão do k6). */
export const TIMEOUT_REQUISICAO = '10s';

/** Estatísticas exibidas no resumo e exportadas no JSON. */
export const ESTATISTICAS = ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)', 'p(99)', 'count'];

/**
 * Monta as opções do k6. O cenário principal recebe a tag fase=carga; as requisições de
 * preparação (setup) e limpeza (teardown) recebem fase=preparacao e fase=limpeza. Os thresholds
 * são aplicados somente às métricas com fase=carga, separando a carga principal da preparação.
 */
export function criarOpcoes(nomeCenario, cenario, limites, limitesDeSeguranca = {}) {
  const thresholds = {
    'http_req_duration{fase:carga}': [`p(95)<${limites.p95}`],
    'http_req_failed{fase:carga}': [`rate<${limites.taxaFalhas}`],
    'checks{fase:carga}': [`rate>${limites.taxaChecks}`],
  };

  // Limites de segurança: interrompem o teste em condições críticas (abortOnFail).
  for (const [metrica, regra] of Object.entries(limitesDeSeguranca)) {
    thresholds[metrica] = [...(thresholds[metrica] || []), regra];
  }

  return {
    scenarios: {
      [nomeCenario]: { ...cenario, tags: { fase: 'carga' } },
    },
    thresholds,
    summaryTrendStats: ESTATISTICAS,
    setupTimeout: '120s',
    teardownTimeout: '120s',
  };
}
