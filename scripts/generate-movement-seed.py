import argparse
import json
from pathlib import Path


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true", help="verify the checked-in asset")
    args = parser.parse_args()

    root = Path(__file__).resolve().parents[1]
    vendor = root / "vendor/free-exercise-db"
    exercises = json.loads((vendor / "exercises.json").read_text(encoding="utf-8"))
    overrides = json.loads((root / "scripts/kind-overrides.json").read_text(encoding="utf-8"))
    ids = {exercise["id"] for exercise in exercises}
    if len(ids) != len(exercises):
        raise ValueError("Duplicate exercise IDs in upstream data")
    if missing := overrides.keys() - ids:
        raise ValueError(f"Overrides name unknown exercise IDs: {sorted(missing)}")

    seed = []
    for exercise in exercises:
        builtin_id = exercise["id"]
        default_kind = "DISTANCE" if exercise["category"] == "cardio" else "WEIGHT_REPS"
        override = overrides.get(builtin_id, {})
        kind = override.get("kind", default_kind)
        entry = {"id": builtin_id, "name": exercise["name"], "kind": kind}
        if kind == "DISTANCE":
            entry["distanceScale"] = override.get("distanceScale", "LONG")
        seed.append(entry)

    asset = root / "app/src/main/assets/movements.json"
    rows = ",\n".join(json.dumps(row, ensure_ascii=False) for row in seed)
    generated = f"[\n{rows}\n]\n".encode("utf-8")
    if args.check:
        if asset.read_bytes() != generated:
            parser.exit(1, "Movement seed is stale. Run python3 scripts/generate-movement-seed.py.\n")
    else:
        asset.write_bytes(generated)


if __name__ == "__main__":
    main()
