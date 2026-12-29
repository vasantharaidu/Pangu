// festival-calendar.js — Perpetual zero-dependency calendar calculator for ALL Indian & International festivals.
// Works automatically for every year (past, present, future) with no hardcoded yearly tables.

const RAD = Math.PI / 180;
const IST_OFFSET_DAYS = 5.5 / 24;
const YEAR_CACHE = new Map();

function normDeg(deg) {
  return ((deg % 360) + 360) % 360;
}

export function gregorianToJd(yearIn, monthIn, day) {
  let y = yearIn;
  let m = monthIn;
  if (m <= 2) {
    y -= 1;
    m += 12;
  }
  const a = Math.floor(y / 100);
  const b = 2 - a + Math.floor(a / 4);
  return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + day + b - 1524.5;
}

export function jdToYmd(jd) {
  const z = Math.floor(jd + 0.5);
  let a = z;
  if (z >= 2299161) {
    const alpha = Math.floor((z - 1867216.25) / 36524.25);
    a = z + 1 + alpha - Math.floor(alpha / 4);
  }
  const b = a + 1524;
  const c = Math.floor((b - 122.1) / 365.25);
  const d = Math.floor(365.25 * c);
  const e = Math.floor((b - d) / 30.6001);
  const day = b - d - Math.floor(30.6001 * e);
  const month = e < 14 ? e - 1 : e - 13;
  const year = month > 2 ? c - 4716 : c - 4715;
  return { year, month, day };
}

export function ymdToEpochDay(year, month, day) {
  return Math.floor(gregorianToJd(year, month, day) + 0.5 - 2440588.0);
}

function jdToEpochDay(jd) {
  return Math.floor(jd + 0.5 - 2440588.0);
}

export function epochDayOf(date = new Date()) {
  return ymdToEpochDay(date.getFullYear(), date.getMonth() + 1, date.getDate());
}

export function epochDayToYmd(epochDay) {
  return jdToYmd(epochDay + 2440587.5);
}

function moonPhaseJd(k) {
  const t = k / 1236.85;
  const t2 = t * t;
  const t3 = t2 * t;
  const t4 = t3 * t;
  let jde = 2451550.09766 + 29.530588861 * k + 0.00015437 * t2 - 0.000000150 * t3 + 0.00000000073 * t4;
  const e = 1 - 0.002516 * t - 0.0000074 * t2;
  const m = normDeg(2.5534 + 29.10535670 * k - 0.0000014 * t2) * RAD;
  const mp = normDeg(201.5643 + 385.81693528 * k + 0.0107582 * t2) * RAD;
  const f = normDeg(160.7108 + 390.67050284 * k - 0.0016118 * t2) * RAD;
  const isNew = Math.abs(k - Math.round(k)) < 0.01;
  jde += isNew
    ? -0.40720 * Math.sin(mp) + 0.17241 * e * Math.sin(m) + 0.01608 * Math.sin(2 * mp) +
      0.01039 * Math.sin(2 * f) + 0.00739 * e * Math.sin(mp - m) - 0.00514 * e * Math.sin(mp + m) +
      0.00208 * e * e * Math.sin(2 * m) - 0.00111 * Math.sin(mp - 2 * f)
    : -0.40614 * Math.sin(mp) + 0.17302 * e * Math.sin(m) + 0.01614 * Math.sin(2 * mp) +
      0.01043 * Math.sin(2 * f) + 0.00734 * e * Math.sin(mp - m) - 0.00515 * e * Math.sin(mp + m) +
      0.00209 * e * e * Math.sin(2 * m) - 0.00111 * Math.sin(mp - 2 * f);
  return jde + IST_OFFSET_DAYS;
}

function siderealSunLon(jd) {
  const t = (jd - 2451545.0) / 36525.0;
  const l0 = normDeg(280.46646 + 36000.76983 * t);
  const m = normDeg(357.52911 + 35999.05029 * t) * RAD;
  const trop = normDeg(l0 + 1.914602 * Math.sin(m) + 0.019993 * Math.sin(2 * m));
  const ayanamsha = 23.85 + (t * 100) * 0.01396;
  return normDeg(trop - ayanamsha);
}

function hijriToJd(hy, hm, hd) {
  return Math.floor((11 * hy + 3) / 30) + 354 * hy + 30 * hm - Math.floor((hm - 1) / 2) + hd + 1948440 - 385 - 0.5;
}

function easterEpochDay(year) {
  const a = year % 19;
  const b = Math.floor(year / 100);
  const c = year % 100;
  const d = Math.floor(b / 4);
  const e = b % 4;
  const f = Math.floor((b + 8) / 25);
  const g = Math.floor((b - f + 1) / 3);
  const h = (19 * a + b - d - g + 15) % 30;
  const i = Math.floor(c / 4);
  const k = c % 4;
  const l = (32 + 2 * e + 2 * i - h - k) % 7;
  const m = Math.floor((a + 11 * h + 22 * l) / 451);
  const month = Math.floor((h + l - 7 * m + 114) / 31);
  const day = ((h + l - 7 * m + 114) % 31) + 1;
  return ymdToEpochDay(year, month, day);
}

function nthWeekdayEpochDay(year, month, targetDowJs, n) {
  // targetDowJs: 0=Sun, 1=Mon, ..., 4=Thu
  const firstDow = new Date(year, month - 1, 1).getDay();
  const delta = (targetDowJs - firstDow + 7) % 7;
  return ymdToEpochDay(year, month, 1 + delta + (n - 1) * 7);
}

function computeYear(year) {
  const map = {};
  const add = (id, startDay, endDay = startDay) => {
    if (!map[id]) map[id] = [];
    map[id].push({ startDay, endDay });
  };
  const addFixed = (id, sm, sd, em = sm, ed = sd) => {
    if (sm < em || (sm === em && sd <= ed)) {
      add(id, ymdToEpochDay(year, sm, sd), ymdToEpochDay(year, em, ed));
    } else {
      add(id, ymdToEpochDay(year - 1, sm, sd), ymdToEpochDay(year, em, ed));
      add(id, ymdToEpochDay(year, sm, sd), ymdToEpochDay(year + 1, em, ed));
    }
  };

  // Fixed Global & Indian Festivals
  addFixed("new_year_world", 12, 27, 1, 5);
  addFixed("lohri", 1, 13);
  addFixed("pongal_world", 1, 14, 1, 17);
  addFixed("au_day", 1, 24, 1, 28);
  addFixed("republic_day_in", 1, 26);
  addFixed("valentines_day", 2, 12, 2, 14);
  addFixed("womens_day", 3, 7, 3, 8);
  addFixed("st_patricks_day", 3, 16, 3, 17);
  addFixed("sakura_jp", 3, 20, 4, 25);
  addFixed("tamil_new_year", 4, 13, 4, 15);
  addFixed("ambedkar_jayanti", 4, 14);
  addFixed("earth_day", 4, 21, 4, 22);
  addFixed("labour_day", 5, 1);
  addFixed("cinco_de_mayo", 5, 5);
  addFixed("canada_day", 6, 29, 7, 2);
  addFixed("july_4", 7, 2, 7, 5);
  addFixed("bastille_day", 7, 13, 7, 14);
  addFixed("sg_national", 8, 5, 8, 12);
  addFixed("independence_day_in", 8, 14, 8, 15);
  addFixed("my_merdeka", 8, 28, 9, 2);
  addFixed("oktoberfest", 9, 20, 10, 6);
  addFixed("gandhi_jayanti", 10, 2);
  addFixed("halloween", 10, 28, 11, 1);
  addFixed("bonfire_uk", 11, 4, 11, 6);
  addFixed("childrens_day_in", 11, 14);
  addFixed("gulf_national", 11, 29, 12, 5);
  addFixed("christmas_world", 12, 1, 12, 26);
  addFixed("christmas_summer", 12, 1, 12, 26);

  // Nth-Weekday Celebrations
  const mothers = nthWeekdayEpochDay(year, 5, 0, 2);
  add("mothers_day", mothers);
  const fathers = nthWeekdayEpochDay(year, 6, 0, 3);
  add("fathers_day", fathers);
  const thanksCa = nthWeekdayEpochDay(year, 10, 1, 2);
  add("thanksgiving_ca", thanksCa - 2, thanksCa);
  const thanksUs = nthWeekdayEpochDay(year, 11, 4, 4);
  add("thanksgiving_us", thanksUs, thanksUs + 2);

  // Computus (Good Friday - Easter Monday)
  const easter = easterEpochDay(year);
  add("easter_spring", easter - 2, easter + 1);

  // Islamic / Hijri Festivals
  const approxHy = Math.floor((year - 622) * 33 / 32);
  for (let hy = approxHy - 1; hy <= approxHy + 2; hy++) {
    const hNy = jdToEpochDay(hijriToJd(hy, 1, 1));
    if (epochDayToYmd(hNy).year === year) add("islamic_new_year", hNy);
    const ashura = jdToEpochDay(hijriToJd(hy, 1, 10));
    if (epochDayToYmd(ashura).year === year) add("ashura", ashura);
    const mawlid = jdToEpochDay(hijriToJd(hy, 3, 12));
    if (epochDayToYmd(mawlid).year === year) add("mawlid", mawlid);
    const ramStart = jdToEpochDay(hijriToJd(hy, 9, 1));
    const ramEnd = jdToEpochDay(hijriToJd(hy, 9, 30));
    if (epochDayToYmd(ramStart).year === year || epochDayToYmd(ramEnd).year === year) {
      add("ramadan", ramStart, ramEnd);
    }
    const eidFitr = jdToEpochDay(hijriToJd(hy, 10, 1));
    if (epochDayToYmd(eidFitr).year === year) add("eid_ramadan", eidFitr, eidFitr + 2);
    const eidAdha = jdToEpochDay(hijriToJd(hy, 12, 10));
    if (epochDayToYmd(eidAdha).year === year) add("eid_adha", eidAdha, eidAdha + 2);
  }

  // Astronomical Lunar & Indian Lunisolar Festivals
  const kStart = Math.floor((year - 2000.1) * 12.3685);
  const newMoons = [];
  const fullMoons = [];
  for (let k = kStart; k <= kStart + 16; k++) {
    const nJd = moonPhaseJd(k);
    const np = jdToYmd(nJd);
    if (np.year === year) newMoons.push({ k, jd: nJd, sign: Math.floor(siderealSunLon(nJd) / 30), ymd: np });
    const fJd = moonPhaseJd(k + 0.5);
    const fp = jdToYmd(fJd);
    if (fp.year === year) fullMoons.push({ k, jd: fJd, sign: Math.floor(siderealSunLon(fJd) / 30), ymd: fp });
  }

  const lny = newMoons.find((n) => (n.ymd.month === 1 && n.ymd.day >= 21) || n.ymd.month === 2);
  if (lny) {
    const lnyDay = jdToEpochDay(lny.jd);
    add("lunar_new_year", lnyDay, lnyDay + 6);
    add("lantern_festival", lnyDay + 14);
    const midAutumn = jdToEpochDay(moonPhaseJd(lny.k + 7.5));
    if (epochDayToYmd(midAutumn).year === year) add("mid_autumn", midAutumn - 1, midAutumn);
  }

  const chaitraNm = newMoons.find((n) => n.sign === 11 && n.ymd.month >= 3);
  if (chaitraNm) {
    const vasant = jdToEpochDay(moonPhaseJd(chaitraNm.k - 2)) + 5;
    if (epochDayToYmd(vasant).year === year) add("vasant_panchami", vasant);
    const shivaratri = jdToEpochDay(moonPhaseJd(chaitraNm.k - 1)) - 1;
    if (epochDayToYmd(shivaratri).year === year) add("maha_shivaratri", shivaratri);
    const holi = jdToEpochDay(moonPhaseJd(chaitraNm.k - 0.5));
    if (epochDayToYmd(holi).year === year) add("holi", holi - 1, holi);
    const ugadi = jdToEpochDay(chaitraNm.jd) + 1;
    add("ugadi", ugadi);
    add("rama_navami", ugadi + 8);
    add("mahavir_jayanti", ugadi + 12);
    const hanuman = jdToEpochDay(moonPhaseJd(chaitraNm.k + 0.5));
    if (epochDayToYmd(hanuman).year === year) add("hanuman_jayanti", hanuman);
    const akshaya = jdToEpochDay(moonPhaseJd(chaitraNm.k + 1)) + 3;
    if (epochDayToYmd(akshaya).year === year) add("akshaya_tritiya", akshaya);
  }

  const buddhaFm = fullMoons.find((f) => f.sign === 0);
  if (buddhaFm) add("buddha_purnima", jdToEpochDay(buddhaFm.jd));

  const ganeshNm = newMoons.find((n) => n.sign === 4);
  if (ganeshNm) {
    const rathYatra = jdToEpochDay(moonPhaseJd(ganeshNm.k - 2)) + 2;
    if (epochDayToYmd(rathYatra).year === year) add("rath_yatra", rathYatra);
    const guruPurnima = jdToEpochDay(moonPhaseJd(ganeshNm.k - 1.5));
    if (epochDayToYmd(guruPurnima).year === year) add("guru_purnima", guruPurnima);
    const rakhi = jdToEpochDay(moonPhaseJd(ganeshNm.k - 0.5));
    if (epochDayToYmd(rakhi).year === year) add("raksha_bandhan", rakhi);
    const janmashtami = rakhi + 8;
    if (epochDayToYmd(janmashtami).year === year) add("janmashtami", janmashtami);
    const ganeshDay = jdToEpochDay(ganeshNm.jd) + 4;
    add("ganesh_chaturthi", ganeshDay, ganeshDay + 2);
  }

  const onamAnchor = ganeshNm ? jdToEpochDay(ganeshNm.jd) - 8 : ymdToEpochDay(year, 8, 30);
  add("onam", onamAnchor - 2, onamAnchor + 2);

  const ashwinNm = newMoons.find((n) => n.sign === 5);
  if (ashwinNm) {
    const navStart = jdToEpochDay(ashwinNm.jd) + 1;
    add("navaratri", navStart, navStart + 8);
    add("dussehra", navStart + 9);
    const karva = jdToEpochDay(moonPhaseJd(ashwinNm.k + 0.5)) + 4;
    if (epochDayToYmd(karva).year === year) add("karva_chauth", karva);
  }

  const diwaliNm = newMoons.find((n) => n.sign === 6);
  if (diwaliNm) {
    const diwaliDay = jdToEpochDay(diwaliNm.jd);
    add("diwali_world", diwaliDay - 2, diwaliDay + 2);
    add("chhath_puja", diwaliDay + 6);
    const gurpurab = jdToEpochDay(moonPhaseJd(diwaliNm.k + 0.5));
    if (epochDayToYmd(gurpurab).year === year) add("guru_nanak_jayanti", gurpurab);
  }

  const karthigaiFm = [...fullMoons].reverse().find((f) => f.sign === 7);
  if (karthigaiFm) add("karthigai_deepam", jdToEpochDay(karthigaiFm.jd));

  return map;
}

export function festivalWindowsForYear(year) {
  if (!YEAR_CACHE.has(year)) {
    YEAR_CACHE.set(year, computeYear(year));
  }
  return YEAR_CACHE.get(year);
}
