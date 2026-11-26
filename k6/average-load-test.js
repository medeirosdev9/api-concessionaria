// Average Load Test: comportamento sob carga normal simulada (hipótese acadêmica de 20 VUs).

import { criarOpcoes } from './shared/config.js';
import { fluxoDoUsuario, limparDados, prepararDados } from './shared/operacoes.js';

export const options = criarOpcoes(
  'carga_media',
  {
    executor: 'ramping-vus',
    startVUs: 0,
    stages: [
      { duration: '30s', target: 20 }, // subida gradual
      { duration: '2m', target: 20 }, // patamar de carga normal
      { duration: '30s', target: 0 }, // descida gradual
    ],
    gracefulRampDown: '10s',
  },
  { p95: 500, taxaFalhas: 0.01, taxaChecks: 0.99 },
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
