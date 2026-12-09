"""Ajoute une colonne `tz` (fuseau IANA) au CSV d'aéroports embarqué.

Source des fuseaux : OpenFlights airports.dat (données publiques), colonne 12.
Le format d'origine est conservé (séparateur `;`, CRLF), la colonne `tz` est
ajoutée en fin de ligne. Les aéroports sans correspondance gardent une colonne
vide : l'app retombe alors sur une estimation par longitude, sans mentir.
"""
import csv
from pathlib import Path

SOURCE_TZ = "/root/.hermes/cache/scratch/airports_openflights.dat"
CSV = Path("/root/projects/suivi-vol-gps/app/src/main/assets/airports.csv")


def charger_fuseaux(path: str) -> tuple[dict[str, str], dict[str, str]]:
    par_iata: dict[str, str] = {}
    par_icao: dict[str, str] = {}
    with open(path, encoding="utf-8") as f:
        for row in csv.reader(f):
            if len(row) < 12:
                continue
            iata, icao, tz = row[4].strip(), row[5].strip(), row[11].strip()
            if not tz or tz == "\\N":
                continue
            if iata and iata != "\\N":
                par_iata.setdefault(iata, tz)
            if icao and icao != "\\N":
                par_icao.setdefault(icao, tz)
    return par_iata, par_icao


def main() -> None:
    par_iata, par_icao = charger_fuseaux(SOURCE_TZ)
    lignes = CSV.read_text(encoding="utf-8").splitlines()
    sortie: list[str] = []
    trouves = total = 0
    for i, ligne in enumerate(lignes):
        ligne = ligne.rstrip("\r")
        if i == 0:
            sortie.append(ligne + ";tz" if not ligne.endswith(";tz") else ligne)
            continue
        parties = ligne.split(";")
        if len(parties) < 10:
            sortie.append(ligne)
            continue
        total += 1
        tz = par_iata.get(parties[1]) or par_icao.get(parties[2]) or ""
        if tz:
            trouves += 1
        sortie.append(ligne + ";" + tz)
    CSV.write_text("\r\n".join(sortie) + "\r\n", encoding="utf-8")
    print(f"{total} aéroports, {trouves} avec fuseau ({trouves * 100 // max(total, 1)} %)")


if __name__ == "__main__":
    main()
