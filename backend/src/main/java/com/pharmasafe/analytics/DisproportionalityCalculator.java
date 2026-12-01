package com.pharmasafe.analytics;

import java.util.*;

/**
 * Exploratory 2x2 measures; no causality, incidence or automated validated-signal classification.
 */
public final class DisproportionalityCalculator {
  private DisproportionalityCalculator() {}

  private static double round(double value) {
    return java.math.BigDecimal.valueOf(value)
        .round(new java.math.MathContext(8, java.math.RoundingMode.HALF_UP))
        .doubleValue();
  }

  public static Map<String, Object> calculate(long av, long bv, long cv, long dv) {
    for (long n : new long[] {av, bv, cv, dv})
      if (n < 0 || n > 1000000000L)
        throw new IllegalArgumentException("Counts must be between zero and one billion");
    double a = av, b = bv, c = cv, d = dv, total = a + b + c + d;
    var out = new LinkedHashMap<String, Object>();
    out.put("analyzedUnits", (long) total);
    out.put("calculationVersion", "PRR_ROR_PEARSON_V1");
    boolean estimable = (a + b) * (c + d) * (a + c) * (b + d) > 0;
    out.put("estimable", estimable);
    if (!estimable) {
      out.put(
          "estimability",
          "Not estimable: both exposure groups and event outcomes need observations");
      return out;
    }
    boolean correction = a == 0 || b == 0 || c == 0 || d == 0;
    double aa = a + (correction ? .5 : 0),
        bb = b + (correction ? .5 : 0),
        cc = c + (correction ? .5 : 0),
        dd = d + (correction ? .5 : 0),
        prr = (aa / (aa + bb)) / (cc / (cc + dd)),
        ror = aa * dd / (bb * cc),
        se = Math.sqrt(1 / aa + 1 / bb + 1 / cc + 1 / dd),
        chi = total * Math.pow(a * d - b * c, 2) / ((a + b) * (c + d) * (a + c) * (b + d));
    out.put("proportionalReportingRatio", round(prr));
    out.put("reportingOddsRatio", round(ror));
    out.put("ror95Lower", round(Math.exp(Math.log(ror) - 1.96 * se)));
    out.put("ror95Upper", round(Math.exp(Math.log(ror) + 1.96 * se)));
    out.put("pearsonChiSquare", round(chi));
    out.put(
        "zeroCellMethod",
        correction
            ? "Haldane–Anscombe: 0.5 added to every cell for PRR/ROR and ROR interval"
            : "No correction required");
    out.put(
        "chiSquareMethod",
        "Pearson statistic on uncorrected counts; sparse tables need expert interpretation");
    out.put(
        "reviewFlag",
        a >= 3 && prr >= 2 && chi >= 4
            ? "Illustrative screening threshold met: evaluate the source series"
            : "Illustrative screening threshold not met; this does not exclude a safety issue");
    return out;
  }
}
