import datetime as dt
import html.parser
import json
import re
import urllib.request
from pathlib import Path


SOURCE_URL = "https://www.csgb.gov.tr/tr/poco-pages/asgari-ucret/"
REPOSITORY_ROOT = Path(__file__).resolve().parents[1]
OUTPUTS = (
    REPOSITORY_ROOT / "asgari-ucret.json",
    REPOSITORY_ROOT / "app" / "src" / "main" / "assets" / "asgari-ucret.json",
)


class PageText(html.parser.HTMLParser):
    def __init__(self):
        super().__init__()
        self.parts = []

    def handle_starttag(self, tag, attrs):
        if tag.lower() in {"br", "p", "div", "tr", "td", "th", "h1", "h2", "h3", "h4", "li"}:
            self.parts.append(" ")

    def handle_data(self, data):
        self.parts.append(data)


def parse_amount(text, pattern):
    match = re.search(pattern, text, flags=re.IGNORECASE)
    if not match:
        raise ValueError("Resmî sayfada ücret değeri bulunamadı.")
    value = float(match.group(1).replace(".", "").replace(",", "."))
    if not value > 0:
        raise ValueError("Ücret değeri pozitif değil.")
    return value


def main():
    year = dt.datetime.now(dt.timezone.utc).year
    request = urllib.request.Request(SOURCE_URL, headers={"User-Agent": "MaasPro-MinimumWageUpdater/1.0"})
    with urllib.request.urlopen(request, timeout=30) as response:
        page = response.read().decode("utf-8", errors="replace")

    parser = PageText()
    parser.feed(page)
    text = re.sub(r"\s+", " ", " ".join(parser.parts))
    period_pattern = re.compile(r"(\d{2})/(\d{2})/(\d{4})\s*-\s*(\d{2})/(\d{2})/(\d{4})")
    period = next((m for m in period_pattern.finditer(text)
                   if int(m.group(3)) == year and int(m.group(1)) == 1 and int(m.group(2)) == 1
                   and int(m.group(4)) == 31 and int(m.group(5)) == 12 and int(m.group(6)) == year), None)
    if period is None:
        print(f"Bakanlık sayfasında {year} dönemi henüz yayımlanmamış; mevcut JSON korunuyor.")
        return

    section = text[period.end():period.end() + 5000]
    number = r"([0-9][0-9.]*,[0-9]{2})"
    gross = parse_amount(section, rf"ASGAR[İI]\s+ÜCRET\s+(?:\|\s*)?{number}")
    net = parse_amount(section, rf"NET\s+ASGAR[İI]\s+ÜCRET\s+(?:\|\s*)?{number}")
    data = {
        "yil": year,
        "gecerlilikBaslangic": f"{year}-01-01",
        "asgariBrut": gross,
        "asgariNet": net,
        "kaynak": SOURCE_URL,
    }
    encoded = json.dumps(data, ensure_ascii=False, indent=2) + "\n"
    for output in OUTPUTS:
        output.parent.mkdir(parents=True, exist_ok=True)
        output.write_text(encoded, encoding="utf-8")
    print(f"{year} asgari ücret verisi çevrimiçi dosyaya ve uygulama içi JSON'a yazıldı.")


if __name__ == "__main__":
    main()
