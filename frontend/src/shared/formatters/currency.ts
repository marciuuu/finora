const DECIMAL_STRING_PATTERN = /^([+-]?)(\d+)(?:\.(\d+))?$/;
const MONTH_YEAR_PATTERN = /^(\d{4})-(0[1-9]|1[0-2])$/;

const BRL_TEMPLATE_FORMATTER = new Intl.NumberFormat("pt-BR", {
  style: "currency",
  currency: "BRL",
});

const INTEGER_PT_BR_FORMATTER = new Intl.NumberFormat("pt-BR", {
  useGrouping: true,
});

const MONTH_PT_BR_FORMATTER = new Intl.DateTimeFormat("pt-BR", {
  month: "long",
  year: "numeric",
  timeZone: "UTC",
});

interface ParsedDecimal {
  isNegative: boolean;
  integerPart: bigint;
  fractionPart: string;
}

function extractBrlTemplate(): { prefix: string; decimalSeparator: string } {
  const parts = BRL_TEMPLATE_FORMATTER.formatToParts(0);
  const currency = parts.find((part) => part.type === "currency")?.value ?? "R$";
  const literal = parts.find((part) => part.type === "literal")?.value ?? "\u00a0";
  const decimalSeparator = parts.find((part) => part.type === "decimal")?.value ?? ",";
  return {
    prefix: `${currency}${literal}`,
    decimalSeparator,
  };
}

const BRL_TEMPLATE = extractBrlTemplate();

function roundHalfEvenToTwoDecimals(rawInt: string, rawFrac: string): bigint {
  if (rawFrac.length <= 2) {
    return BigInt(`${rawInt}${rawFrac.padEnd(2, "0")}`);
  }

  let scaled = BigInt(`${rawInt}${rawFrac.slice(0, 2)}`);
  const nextDigit = rawFrac.charAt(2);
  const hasTrailingNonZero = /[1-9]/.test(rawFrac.slice(3));

  const shouldRoundUp =
    nextDigit > "5" ||
    (nextDigit === "5" && (hasTrailingNonZero || scaled % 2n !== 0n));

  if (shouldRoundUp) {
    scaled += 1n;
  }
  return scaled;
}

function parseDecimalString(decimalValue: string): ParsedDecimal {
  const trimmed = decimalValue.trim();
  const match = DECIMAL_STRING_PATTERN.exec(trimmed);
  if (!match) {
    throw new Error(`Valor decimal inválido: "${decimalValue}"`);
  }

  const sign = match[1] ?? "";
  const rawInt = match[2] ?? "0";
  const rawFrac = match[3] ?? "";
  const scaledCents = roundHalfEvenToTwoDecimals(rawInt, rawFrac);

  return {
    isNegative: sign === "-" && scaledCents > 0n,
    integerPart: scaledCents / 100n,
    fractionPart: (scaledCents % 100n).toString().padStart(2, "0"),
  };
}

function formatUnsignedAmount(parsed: ParsedDecimal): string {
  const groupedInteger = INTEGER_PT_BR_FORMATTER.format(parsed.integerPart);
  return `${BRL_TEMPLATE.prefix}${groupedInteger}${BRL_TEMPLATE.decimalSeparator}${parsed.fractionPart}`;
}

export function formatCurrencyBrl(decimalValue: string): string {
  const parsed = parseDecimalString(decimalValue);
  const formatted = formatUnsignedAmount(parsed);
  return parsed.isNegative ? `-${formatted}` : formatted;
}

export function formatIncomeBrl(decimalValue: string): string {
  const parsed = parseDecimalString(decimalValue);
  return `+ ${formatUnsignedAmount(parsed)}`;
}

export function formatExpenseBrl(decimalValue: string): string {
  const parsed = parseDecimalString(decimalValue);
  return `- ${formatUnsignedAmount(parsed)}`;
}

export function formatPercentagePtBr(decimalValue: string): string {
  const parsed = parseDecimalString(decimalValue);
  const groupedInteger = INTEGER_PT_BR_FORMATTER.format(parsed.integerPart);
  const sign = parsed.isNegative ? "-" : "";
  return `${sign}${groupedInteger}${BRL_TEMPLATE.decimalSeparator}${parsed.fractionPart}%`;
}

export function isZeroDecimal(decimalValue: string): boolean {
  const parsed = parseDecimalString(decimalValue);
  return parsed.integerPart === 0n && parsed.fractionPart === "00";
}

export function isNegativeDecimal(decimalValue: string): boolean {
  return parseDecimalString(decimalValue).isNegative;
}

export function formatMonthLabelPtBr(month: string): string {
  const match = MONTH_YEAR_PATTERN.exec(month.trim());
  if (!match) {
    return month;
  }

  const year = Number.parseInt(match[1] ?? "2000", 10);
  const monthNumber = Number.parseInt(match[2] ?? "1", 10);
  const formatted = MONTH_PT_BR_FORMATTER.format(new Date(Date.UTC(year, monthNumber - 1, 1)));
  return formatted.charAt(0).toUpperCase() + formatted.slice(1);
}

export function shiftMonthYear(month: string, deltaMonths: number): string {
  const match = MONTH_YEAR_PATTERN.exec(month.trim());
  if (!match) {
    return month;
  }

  const year = Number.parseInt(match[1] ?? "2000", 10);
  const monthNumber = Number.parseInt(match[2] ?? "1", 10);
  const shifted = new Date(Date.UTC(year, monthNumber - 1 + deltaMonths, 1));
  const nextYear = String(shifted.getUTCFullYear()).padStart(4, "0");
  const nextMonth = String(shifted.getUTCMonth() + 1).padStart(2, "0");
  return `${nextYear}-${nextMonth}`;
}
