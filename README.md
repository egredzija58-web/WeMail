# WeMail

Klijent e-pošte za Android, GTK4 / Adwaita izgled, više računa (do 3), kartice računa na dnu.

## Verzija 0.1.x: Gmail

- **Gmail prijava** preko Googlea (Google Identity Services, AuthorizationClient): odabir Google računa s telefona i
  Googleov prozor za dozvolu. Lozinka se nikad ne upisuje u WeMail. Opseg `https://mail.google.com/`.
- **Sinkronizacija** preko Gmail API-ja: zadnjih 40 razgovora iz Pristigle pošte, 15 iz Poslanog i 10 iz Neželjene pošte.
  Ručno (tipka gore lijevo, povuci listu i drži 2 s), pri pokretanju i automatski u pozadini (WorkManager) s obavijestima.
- **Slanje i odgovaranje** preko Gmaila (u istom razgovoru), 5 s za poništavanje, Izlazna pošta za neposlane.
- Pročitano / nepročitano, Arhiviraj, Neželjena pošta, Pristigla pošta i brisanje (u Gmailovo Smeće, s Poništi) idu i na Gmail.
  Prikvačeno, utišano, sjenčanje i blokirani pošiljatelji su samo u WeMailu (blokirani idu u Neželjenu poštu).
- Privici se preuzimaju i otvaraju u drugoj aplikaciji.
- Outlook, Yahoo i IMAP dolaze kasnije.

Svaki novi build dobiva sljedeći broj: 0.1.1, 0.1.2 …  (0.0.x je bila testna verzija s lažnim mailovima.)

## Google Cloud

Projekt **WeMail** (`wemail-518210`): Gmail API uključen, zaslon pristanka *External* u načinu *Testing*
(prijava radi samo za testne korisnike dodane u Google Auth Platform → Audience), Android OAuth klijent
`com.egredzija.wemail` sa SHA-1 pravog ključa.

## Preuzimanje

Svaki push pokreće GitHub Actions koji izgradi potpisani APK i objavi ga pod **Releases** (ostaju zadnje dvije verzije).

## Potpisni ključ

Pravi ključ nije u repozitoriju. Build ga uzima iz GitHub tajni `RELEASE_KEYSTORE_B64` (keystore u base64) i
`RELEASE_KEY_PASSWORD`. Bez njih build namjerno ne prolazi. Ključ čuvaj na sigurnom: bez njega se nove verzije
ne mogu instalirati preko starih, a Google prijava ovisi o njegovom SHA-1 otisku.

## Boje

Boje su iste kao u gWorku (od 0.1.51): **svijetla = GNOME Adwaita**, **tamna = Ubuntu Yaru dark**, izbor Sustav / Svijetla / Tamna.
Boja naglaska radi kao u GNOME-u: odabrana boja je podloga, a tekst i ikone koriste njezinu tamniju (svijetla tema) ili svjetliju (tamna tema) inačicu.
Zadani naglasak je Ubuntu narančasta #E95420. Ikona: podloga #2C2C2C, pisma #9A9A9A i #E95420 (80 % veličine), preklopi tamnosivi.
Stara VVall-e paleta ostaje u `docs/boje/` samo kao arhiva.
