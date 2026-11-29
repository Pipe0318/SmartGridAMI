param(
    [string]$HostName = "swarch@10.147.20.65",
    [string]$RemoteDirectory = "~/ingesoft_iv_proyecto_final_datos/dataset_anual_completo"
)

$ErrorActionPreference = "Stop"
$python = @'
import base64, csv, os
root = os.path.expanduser(os.fsdecode(base64.b64decode("__ROOT_B64__")))
names = ["balance_mensual_referencia.csv", "circuitos.csv", "eventos_cuadrillas.csv", "medidores.csv", "telemetria_ami_piloto.csv", "transformadores.csv"]
window_bytes = 4096
def decode(data):
    if data.startswith(b"\xef\xbb\xbf"):
        return data.decode("utf-8-sig"), "UTF-8 BOM"
    try:
        return data.decode("utf-8"), "UTF-8 valid sample"
    except UnicodeDecodeError:
        return data.decode("latin-1"), "not valid UTF-8 sample; Latin-1 display fallback only"
def sample(handle, size, offset):
    handle.seek(offset)
    data = handle.read(window_bytes)
    if offset > 0:
        boundary = data.find(b"\n")
        data = b"" if boundary < 0 else data[boundary + 1:]
    decoded, encoding = decode(data)
    return decoded.splitlines()[:4], encoding
for name in names:
    path = os.path.join(root, name)
    if not os.path.isfile(path) or not os.access(path, os.R_OK):
        print("FILE", name, "MISSING_OR_UNREADABLE")
        continue
    size = os.path.getsize(path)
    print("\nFILE", name, "bytes=" + str(size))
    with open(path, "rb") as handle:
        first, encoding = sample(handle, size, 0)
        middle, _ = sample(handle, size, max(0, size // 2))
        end, _ = sample(handle, size, max(0, size - window_bytes))
    print("sample_encoding_hint=" + encoding)
    for label, lines in [("first", first), ("middle", middle), ("end", end)]:
        print(label + "_sample:")
        for line in lines:
            print(repr(line))
    if first:
        header = first[0]
        scores = []
        for delimiter in [",", ";", "\t", "|"]:
            try:
                cells = next(csv.reader([header], delimiter=delimiter))
                scores.append((len(cells), delimiter.encode("unicode_escape").decode("ascii")))
            except Exception:
                scores.append((0, delimiter.encode("unicode_escape").decode("ascii")))
        print("header_delimiter_candidates=" + repr(sorted(scores, reverse=True)))
'@

$rootEncoded = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($RemoteDirectory))
$python = $python.Replace("__ROOT_B64__", $rootEncoded)
$scriptEncoded = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($python))
$remoteCommand = "python3 -c `"exec(__import__('base64').b64decode('$scriptEncoded'))`""

& ssh -o BatchMode=yes -o ConnectTimeout=10 -o StrictHostKeyChecking=yes $HostName $remoteCommand
if ($LASTEXITCODE -ne 0) {
    throw "Read-only SSH inspection failed with exit code $LASTEXITCODE. Check host-key trust and SSH key/agent availability; no credentials were requested or stored."
}
