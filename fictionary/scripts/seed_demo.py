#!/usr/bin/env python3
"""
Siembra datos de demostración usando la API REST de Fictionary (la aplicación debe estar
arrancada con la base de datos y la clave de TMDB configuradas):

    python3 fictionary/scripts/seed_demo.py                       # 100 usuarios en localhost:8080
    python3 fictionary/scripts/seed_demo.py --users 50 --seed 7   # otra tanda

- Crea N usuarios (contraseña Demo1234, email nombre@demo.fictionary.test). Los que ya
  existían de antes no se tocan. Si un usuario demo ya existe se reutiliza (login).
- Cada usuario tiene 2-3 géneros favoritos, publica unas cuantas recomendaciones al azar
  (sobre todo de sus géneros) y se siguen entre ellos.
- Cada usuario hace entre --min-ratings (10) y --max-ratings (50) valoraciones a recomendaciones
  de otros, con notas coherentes con la «calidad» de cada recomendación.
Como todo pasa por la API, los Critic Points salen del cálculo real de la aplicación.
Solo usa la biblioteca estándar de Python 3.
"""
import argparse
import json
import random
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

PASSWORD = "Demo1234"
EMAIL_DOMAIN = "demo.fictionary.test"

FIRST = ["lucia", "mateo", "sofia", "hugo", "martina", "pablo", "valeria", "daniel", "paula",
         "alvaro", "carla", "adrian", "noa", "izan", "irene", "dario", "marta", "oscar",
         "elena", "ruben", "sara", "javier", "alba", "marcos", "nuria", "bruno", "laia",
         "gael", "claudia", "ivan", "ines", "samuel", "julia", "leo", "aitana", "nico",
         "olivia", "unai", "triana", "rafa"]
LAST = ["cine", "serie", "critico", "peli", "fan", "movie", "sofa", "maraton", "guion",
        "butaca", "trama", "clapper", "reel", "plano", "escena", "palomitas", "fotograma",
        "vhs", "indie", "noir"]

OPENINGS = [
    "Una joya que casi nadie conoce.", "Me ha sorprendido muchísimo.", "Imprescindible si te gusta el género.",
    "La vi sin esperar nada y me enganchó.", "Tiene un ritmo y una atmósfera increíbles.",
    "Mucho mejor de lo que dice su fama.", "Para ver con calma y sin móvil.",
    "Los personajes están muy bien escritos.", "Un final que no me esperaba.",
    "Te la recomiendo sin dudarlo.", "Perfecta para una tarde de domingo.",
    "Dirección y banda sonora de diez.",
]
CLOSINGS = [
    "Merece más atención.", "La he repetido ya dos veces.", "Dadle una oportunidad.",
    "Se me hizo cortísima.", "Pocas veces veo algo tan redondo.", "No os arrepentiréis.",
    "Ideal para descubrir algo distinto.", "Me quedé pensando en ella días.",
]


class Api:
    def __init__(self, base):
        self.base = base.rstrip("/")

    def call(self, method, path, body=None, token=None):
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(self.base + path, data=data, method=method)
        req.add_header("Content-Type", "application/json")
        if token:
            req.add_header("Authorization", "Bearer " + token)
        try:
            with urllib.request.urlopen(req, timeout=60) as resp:
                raw = resp.read().decode()
                return resp.status, (json.loads(raw) if raw else None)
        except urllib.error.HTTPError as e:
            raw = e.read().decode()
            try:
                return e.code, json.loads(raw)
            except ValueError:
                return e.code, raw


def build_title_pool(api, rng, per_call):
    """Títulos reales de TMDB a través del propio buscador de la aplicación."""
    pool = {}
    for media in ("MOVIE", "TV"):
        status, genres = api.call("GET", "/api/catalog/genres?type=" + media)
        if status != 200 or not genres:
            sys.exit("No se pudieron leer los géneros: ¿está la aplicación arrancada y con clave de TMDB?")
        for g in genres:
            for niche, max_page in ((False, 6), (True, 3)):
                q = {"type": media, "genre": g["id"], "page": rng.randint(1, max_page)}
                if niche:
                    q["niche"] = "true"
                status, page = api.call("GET", "/api/catalog/browse?" + urllib.parse.urlencode(q))
                if status != 200 or not page:
                    continue
                results = [t for t in page["results"] if t.get("genres")]
                rng.shuffle(results)
                for t in results[:per_call]:
                    pool[(t["mediaType"], t["tmdbId"])] = {
                        "tmdbId": t["tmdbId"], "mediaType": t["mediaType"], "name": t["name"],
                        "genres": set(t["genres"]),
                    }
    return list(pool.values())


def make_usernames(rng, n):
    names = set()
    while len(names) < n:
        names.add(f"{rng.choice(FIRST)}_{rng.choice(LAST)}{rng.randint(1, 99)}")
    return sorted(names)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--base", default="http://localhost:8080")
    ap.add_argument("--users", type=int, default=100)
    ap.add_argument("--seed", type=int, default=42)
    ap.add_argument("--min-ratings", type=int, default=10)
    ap.add_argument("--max-ratings", type=int, default=50)
    ap.add_argument("--min-recs", type=int, default=6)
    ap.add_argument("--max-recs", type=int, default=15)
    ap.add_argument("--per-call", type=int, default=5, help="títulos que se toman de cada consulta a TMDB")
    args = ap.parse_args()

    rng = random.Random(args.seed)
    api = Api(args.base)
    t0 = time.time()

    print("Reuniendo títulos de TMDB...")
    pool = build_title_pool(api, rng, args.per_call)
    all_genres = sorted({g for t in pool for g in t["genres"]})
    print(f"  {len(pool)} títulos en {len(all_genres)} géneros")
    if len(pool) < 40:
        sys.exit("Muy pocos títulos: revisa la clave de TMDB de la aplicación.")

    # ---- usuarios
    users = []
    for name in make_usernames(rng, args.users):
        email = f"{name}@{EMAIL_DOMAIN}"
        status, body = api.call("POST", "/api/auth/register",
                                {"username": name, "email": email, "password": PASSWORD})
        if status == 409:  # ya existía de una tanda anterior
            status, body = api.call("POST", "/api/auth/login", {"email": email, "password": PASSWORD})
        if status not in (200, 201) or not body:
            print(f"  (omito {name}: {status})")
            continue
        users.append({"name": name, "id": body["userId"], "token": body["token"],
                      "fav": set(rng.sample(all_genres, rng.randint(2, 3))), "recs": []})
    print(f"  {len(users)} usuarios listos")

    # ---- recomendaciones (al azar, sobre todo de sus géneros favoritos)
    by_genre = {}
    for t in pool:
        for g in t["genres"]:
            by_genre.setdefault(g, []).append(t)
    all_recs = []
    for u in users:
        wanted = rng.randint(args.min_recs, args.max_recs)
        chosen = {}
        tries = 0
        while len(chosen) < wanted and tries < wanted * 6:
            tries += 1
            if rng.random() < 0.75:
                t = rng.choice(by_genre[rng.choice(sorted(u["fav"]))])
            else:
                t = rng.choice(pool)
            chosen[(t["mediaType"], t["tmdbId"])] = t
        for t in chosen.values():
            text = f"{rng.choice(OPENINGS)} {rng.choice(CLOSINGS)}"
            status, rec = api.call("POST", "/api/recommendations",
                                   {"tmdbId": t["tmdbId"], "mediaType": t["mediaType"], "text": text},
                                   token=u["token"])
            if status == 201:
                r = {"id": rec["id"], "owner": u, "genres": t["genres"],
                     "quality": min(10.0, max(3.0, rng.gauss(7.2, 1.6)))}
                u["recs"].append(r)
                all_recs.append(r)
    print(f"  {len(all_recs)} recomendaciones publicadas")

    # ---- seguimientos (prefieren a quien comparte géneros)
    follows = 0
    for u in users:
        others = [o for o in users if o is not u]
        shared = [o for o in others if u["fav"] & o["fav"]]
        n = min(len(others), rng.randint(8, 25))
        targets = set()
        pool_pref = shared if shared else others
        while len(targets) < n:
            targets.add(rng.choice(pool_pref if rng.random() < 0.7 else others)["id"])
        for tid in targets:
            status, _ = api.call("POST", f"/api/users/{tid}/follow", token=u["token"])
            if status in (200, 201, 204):
                follows += 1
    print(f"  {follows} seguimientos")

    # ---- valoraciones entre ellos (10-50 por usuario)
    total = 0
    for u in users:
        candidates = [r for r in all_recs if r["owner"] is not u]
        liked = [r for r in candidates if r["genres"] & u["fav"]]
        want = min(rng.randint(args.min_ratings, args.max_ratings), len(candidates))
        picked = {}
        while len(picked) < want:
            r = rng.choice(liked) if liked and rng.random() < 0.7 else rng.choice(candidates)
            picked[r["id"]] = r
        for r in picked.values():
            score = int(round(min(10, max(1, r["quality"] + rng.gauss(0, 1.3)))))
            status, _ = api.call("POST", f"/api/recommendations/{r['id']}/ratings",
                                 {"score": score}, token=u["token"])
            if status == 200:
                total += 1
    print(f"  {total} valoraciones")
    print(f"Hecho en {time.time() - t0:.0f} s. Usuarios demo: <nombre>@{EMAIL_DOMAIN} / {PASSWORD}")


if __name__ == "__main__":
    main()
