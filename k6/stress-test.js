// Stress Test: carga crescente até 100 VUs (5 vezes a carga normal), observando degradação.

import { criarOpcoes } from './shared/config.js';
import { fluxoDoUsuario, limparDados, prepararDados } from './shared/operacoes.js';

export const options = criarOpcoes(
  'estresse',
  {
    executor: 'ramping-vus',
    startVUs: 0,
    stages: [
      { duration: '30s', target: 20 }, // subida até a carga normal
      { duration: '30s', target: 20 }, // patamar de carga normal
      { duration: '30s', target: 50 }, // subida até 2,5x a carga normal
      { duration: '30s', target: 50 }, // patamar intermediário
      { duration: '30s', target: 100 }, // subida até 5x a carga normal (limite máximo; não há aumento automático)
      { duration: '90s', target: 100 }, // patamar de estresse
      { duration: '60s', target: 0 }, // descida gradual (recuperação)
    ],
    gracefulRampDown: '10s',
  },
  { p95: 1000, taxaFalhas: 0.05, taxaChecks: 0.95 },
  {
    // Interrupção de segurança em condições críticas, para não sobrecarregar o notebook à toa:
    // avaliadas somente após 30 s, encerram o teste se as falhas passarem de 30%
    // ou se o p95 acumulado passar de 5 s (5x o limite de aprovação).
    'http_req_failed{fase:carga}': { threshold: 'rate<0.30', abortOnFail: true, delayAbortEval: '30s' },
    'http_req_duration{fase:carga}': { threshold: 'p(95)<5000', abortOnFail: true, delayAbortEval: '30s' },
  },
);

export function setup() {
  return prepararDados();
}

export default function (dados) {
  fluxoDoUsuario(dados);
}

export function teardown(dados) {
  limparDados(dados);
}
