"""Vérifier ou restaurer les fichiers archivés par les benchmarks Trend et Rainbow."""
import argparse
import hashlib
import json
from pathlib import Path
from tempfile import NamedTemporaryFile

ARCHIVE = Path(__file__).resolve().parent
PROJECT = ARCHIVE.parents[2]
CHUNK_SIZE = 1024 * 1024


def safe_path(root, relative):
    root = root.resolve()
    path = (root / relative).resolve()
    if not path.is_relative_to(root) or path == root:
        raise ValueError(f"Chemin hors du dossier : {relative}")
    return path


def open_source(record):
    path = safe_path(ARCHIVE, record["path"])
    encoding = record["encoding"]
    if encoding == "identity":
        return path.open("rb")
    if encoding == "zstd":
        try:
            from compression import zstd
        except ModuleNotFoundError:
            try:
                import zstandard as zstd
            except ModuleNotFoundError as e:
                raise RuntimeError("Décompression Zstandard : utiliser Python 3.14+ ou le paquet zstandard.") from e
        return zstd.open(path, "rb")
    raise ValueError(f"Compression inconnue : {encoding}")


def measure(source, destination=None):
    digest = hashlib.sha256()
    size = 0
    while block := source.read(CHUNK_SIZE):
        digest.update(block)
        size += len(block)
        if destination is not None:
            destination.write(block)
    return size, digest.hexdigest()


def expected(record):
    return record["original_bytes"], record["sha256"]


def verify(record):
    path = safe_path(ARCHIVE, record["path"])
    if path.stat().st_size != record["stored_bytes"]:
        raise ValueError(f"Taille d'archive inattendue : {record['path']}")
    with open_source(record) as source:
        if measure(source) != expected(record):
            raise ValueError(f"Contenu d'archive inattendu : {record['path']}")


def destination_for(record, root):
    group = record["group"]
    directory = "research-exports" if group == "exports" else group
    return safe_path(root, f"{directory}/{record['restore']}")


def restore(records, root, overwrite):
    pending = []
    skipped = 0
    for record in records:
        destination = destination_for(record, root)
        if destination.exists():
            with destination.open("rb") as current:
                if measure(current) == expected(record):
                    skipped += 1
                    continue
            if not overwrite:
                raise FileExistsError(f"Contenu local différent : {destination}. Option explicite : --overwrite.")
        pending.append((record, destination))

    for record, destination in pending:
        destination.parent.mkdir(parents=True, exist_ok=True)
        temporary = None
        try:
            with NamedTemporaryFile(dir=destination.parent, delete=False) as copy:
                temporary = Path(copy.name)
                with open_source(record) as source:
                    if measure(source, copy) != expected(record):
                        raise ValueError(f"Contenu d'archive inattendu : {record['path']}")
            temporary.replace(destination)
        finally:
            if temporary is not None:
                temporary.unlink(missing_ok=True)
    return len(pending), skipped


def main():
    manifest = json.loads((ARCHIVE / "manifest.json").read_text(encoding="utf-8"))
    if manifest["version"] != 1:
        raise ValueError("Version de manifeste inconnue.")
    files = manifest["files"]
    groups = sorted({r["group"] for r in files})
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("list", "verify", "restore"))
    parser.add_argument("--group", action="append", choices=groups, help="Groupe à traiter. Répétable.")
    parser.add_argument("--out", type=Path, default=PROJECT / "target", help="Racine de restauration.")
    parser.add_argument("--overwrite", action="store_true", help="Remplacer les fichiers locaux différents.")
    args = parser.parse_args()
    selected = [r for r in files if not args.group or r["group"] in args.group]
    if args.action == "list":
        for group in groups:
            records = [r for r in selected if r["group"] == group]
            if records:
                print(f"{group:27} {len(records):3} fichiers   {sum(r['original_bytes'] for r in records) / 1024**2:7.1f} Mio restaurés")
    elif args.action == "verify":
        for record in selected:
            verify(record)
        print(f"{len(selected)} fichiers intègres.")
    else:
        restored, skipped = restore(selected, args.out, args.overwrite)
        print(f"{restored} fichiers restaurés, {skipped} déjà identiques.")


if __name__ == "__main__":
    main()
