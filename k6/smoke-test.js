// Smoke Test: valida o script e a API sob carga mínima (1 VU por 30 s) antes dos testes intensos.

import { criarOpcoes } from './shared/config.js';
import { fluxoDoUsuario, limparDados, prepararDados } from './shared/operacoes.js';

export const options = criarOpcoes(
  'smoke',
  {
    executor: 'constant-vus',
    vus: 1,
    duration: '30s',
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
