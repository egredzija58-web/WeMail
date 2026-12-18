# WeMail

Klijent e-pošte za Android, GTK4 / Adwaita izgled, više računa (Gmail i ostali) bez Google računa u sustavu.

## Verzije 0.0.x: testna (dummy) verzija

Ova verzija nema pravu e-poštu. Služi za isprobavanje izgleda i ponašanja:

- **Lažno dodavanje računa**, najviše 3 (Gmail, Outlook, Yahoo, IMAP). Lozinka se ne provjerava i ne sprema.
- **Lažni mailovi**: svaka ručna sinkronizacija (tipka gore lijevo ili „povuci listu i drži 2 s”) doda 1–3 maila po računu,
  dio njih kao odgovori u postojećim razgovorima, neki s prilozima.
- **Automatska sinkronizacija** (Postavke → Sinkronizacija) svaki put doda jedan lažni mail i pošalje obavijest.
- Kartice računa na dnu, prikvačeni razgovori, sjenčanje, utišavanje, brisanje povlačenjem ulijevo.
- Razgovor kao poruke ili kao cijeli mailovi, odgovor samo jednoj osobi, pregled priloga u aplikaciji.
- Postavke izgleda (teme gray-orange / dark-green, svijetla / tamna, boja isticanja), izgled liste, obavijesti po računu i noćni mod.

Svaki novi build testne verzije dobiva sljedeći broj: 0.0.2, 0.0.3 … do 0.0.99.
Kad se ukloni testni dio i doda prava e-pošta, verzija prelazi na **0.1**.

## Preuzimanje

Svaki push na `main` pokreće GitHub Actions koji izgradi APK i objavi ga pod **Releases** (označeno kao pre-release).

## Potpisni ključ

`app/dummy.keystore` služi **samo za testnu verziju** da se nove 0.0.x verzije instaliraju preko starih.
Za 0.1 se radi novi ključ koji se drži u GitHub secretu, nikad u repozitoriju.

## Boje

Sve boje, od ikone do cijele aplikacije, dolaze iz VVall-e palete u `docs/boje/` (`vvalle_boje.json` je izvor).
Zadana tema je **gray-orange** (VVall-e orange_egro), druga je **dark-green** (egro_green); svijetle verzije izvedene su iz istih tonova, s jačim kontrastom.
Logo koristi `brand_orange` (#e95420) i `accent_lo` na pozadini `bg`.
