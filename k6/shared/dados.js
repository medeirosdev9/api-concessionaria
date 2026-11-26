// Geração de dados fictícios e de placas únicas e válidas.

const LETRAS = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';
const ALFANUMERICOS = '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ';

/** Combinações disponíveis após a letra de prefixo: 26 * 26 * 10 * 36 * 100. */
const CAPACIDADE_POR_PREFIXO = 26 * 26 * 10 * 36 * 100; // 24.336.000

/** Prefixo das placas cadastradas na preparação (veículos iniciais). */
export const PREFIXO_INICIAIS = 'S';

/** Prefixo das placas cadastradas pelos usuários virtuais durante a carga. */
export const PREFIXO_CARGA = 'K';

/** Limite de iterações por usuário virtual reservado no espaço de placas. */
const ITERACOES_MAX_POR_VU = 200000;

/** Limite de usuários virtuais suportado pelo esquema (100 VUs * 200.000 iterações < capacidade). */
const VUS_MAX = 100;

/**
 * Converte um número sequencial em uma placa Mercosul válida (LLL9X99), de forma determinística
 * e bijetiva: números distintos geram placas distintas. Quando o quinto caractere é um dígito,
 * a placa também corresponde ao formato antigo (LLL9999); ambos são aceitos pela API.
 */
export function placaDe(prefixo, numero) {
  if (!Number.isInteger(numero) || numero < 0 || numero >= CAPACIDADE_POR_PREFIXO) {
    throw new Error(`Número de placa fora do intervalo: ${numero}`);
  }
  let n = numero;
  const d3 = n % 100;
  n = Math.floor(n / 100);
  const x = n % 36;
  n = Math.floor(n / 36);
  const d1 = n % 10;
  n = Math.floor(n / 10);
  const l3 = n % 26;
  const l2 = Math.floor(n / 26);
  return `${prefixo}${LETRAS[l2]}${LETRAS[l3]}${d1}${ALFANUMERICOS[x]}${String(d3).padStart(2, '0')}`;
}

/**
 * Placa exclusiva de um usuário virtual em uma iteração. A unicidade é garantida pela
 * combinação (ID do VU no teste, número da iteração), e não por números aleatórios:
 * cada VU ocupa uma faixa própria de 200.000 números, e o prefixo K nunca coincide com o
 * prefixo S dos veículos iniciais.
 */
export function placaDaIteracao(idVu, iteracao) {
  if (idVu < 1 || idVu > VUS_MAX) {
    throw new Error(`ID de usuário virtual fora do suportado (1..${VUS_MAX}): ${idVu}`);
  }
  if (iteracao < 0 || iteracao >= ITERACOES_MAX_POR_VU) {
    throw new Error(`Iteração fora do suportado (0..${ITERACOES_MAX_POR_VU - 1}): ${iteracao}`);
  }
  return placaDe(PREFIXO_CARGA, (idVu - 1) * ITERACOES_MAX_POR_VU + iteracao);
}

/** Placa do i-ésimo veículo inicial. */
export function placaInicial(indice) {
  return placaDe(PREFIXO_INICIAIS, indice);
}

const MODELOS = [
  { marca: 'Toyota', modelo: 'Corolla XEi' },
  { marca: 'Honda', modelo: 'Civic Touring' },
  { marca: 'Volkswagen', modelo: 'Polo Highline' },
  { marca: 'Fiat', modelo: 'Argo Drive' },
  { marca: 'Chevrolet', modelo: 'Onix LT' },
  { marca: 'Hyundai', modelo: 'HB20 Comfort' },
];
const CORES = ['Prata', 'Preto', 'Branco', 'Cinza', 'Vermelho', 'Azul'];
const STATUS = ['DISPONIVEL', 'RESERVADO', 'VENDIDO'];

/** Veículo fictício e válido, derivado de forma determinística do número informado. */
export function veiculoFicticio(placa, numero) {
  const { marca, modelo } = MODELOS[numero % MODELOS.length];
  return {
    marca,
    modelo,
    ano: 2015 + (numero % 10),
    placa,
    cor: CORES[numero % CORES.length],
    quilometragem: (numero % 50) * 1000,
    preco: Number((60000 + (numero % 100) * 1250.5).toFixed(2)),
    status: 'DISPONIVEL',
  };
}

/** Status dos veículos iniciais, distribuído igualmente entre os três valores do enum. */
export function statusInicial(indice) {
  return STATUS[indice % STATUS.length];
}
