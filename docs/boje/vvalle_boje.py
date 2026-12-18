"""Boje VVall-e aplikacija – izvor: VVall-e_play 1.5.0.

    from vvalle_boje import TEME, BOJE
    BOJE["pgm"], TEME["orange_egro"]["accent"]
"""

ZADANA_TEMA = "orange_egro"

TEME = {
    # orange_egro – tamna, narančasti naglasci (zadana tema)
    "orange_egro": {
        "bg": "#18191c",                # pozadina prozora
        "bg2": "#121315",               # tamnija pozadina (trake, kartice panela)
        "surface": "#24262a",           # površina tipki i polja
        "hover": "#2e3135",             # površina pod mišem
        "border": "#34373d",            # obrub tipki i polja
        "fg": "#e7e2dc",                # tekst
        "dim": "#9b958e",               # prigušeni tekst (opisi)
        "accent": "#bc5a34",            # naglasak – narančasta (SPREMI, odabrano, kvačice)
        "accent_hi": "#cd6c45",         # naglasak – svjetliji (hover)
        "accent_lo": "#934428",         # naglasak – tamniji (pritisnuto, obrub uključenog)
        "accent_fg": "#fff6ee",         # tekst na naglasku
        "popover": "#1f2124",           # iskačući prozori i izbornici
        "tooltip_bg": "#0c0d0e",        # oblačić s opisom
        "btn_active": "#1d1f22",        # pritisnuta tipka
        "switch_off": "#3a3d42",        # isključen prekidač
        "trough": "#34373c",            # staza klizača
        "progress_trough": "#2c2f33",   # staza trake napretka
        "layer_1": "#bc5a34",           # boja layera 1
        "layer_2": "#84352c",           # boja layera 2
        "layer_3": "#c27a52",           # boja layera 3
    },
    # egro_green – vrlo tamna, tamnozeleni naglasci
    "egro_green": {
        "bg": "#0f1011",                # pozadina prozora
        "bg2": "#09090a",               # tamnija pozadina
        "surface": "#17181a",           # površina tipki i polja
        "hover": "#202224",             # površina pod mišem
        "border": "#26292b",            # obrub
        "fg": "#e2e6e1",                # tekst
        "dim": "#8a918b",               # prigušeni tekst
        "accent": "#1d6b3c",            # naglasak – zelena
        "accent_hi": "#27864d",         # naglasak – svjetliji
        "accent_lo": "#134a29",         # naglasak – tamniji
        "accent_fg": "#effaf2",         # tekst na naglasku
        "popover": "#141517",           # iskačući prozori
        "tooltip_bg": "#070708",        # oblačić
        "btn_active": "#111213",        # pritisnuta tipka
        "switch_off": "#2a2d30",        # isključen prekidač
        "trough": "#25282b",            # staza klizača
        "progress_trough": "#1e2023",   # staza trake napretka
        "layer_1": "#1d6b3c",           # boja layera 1
        "layer_2": "#2d5a45",           # boja layera 2
        "layer_3": "#4e8f5e",           # boja layera 3
    },
}

# iste u svim temama
BOJE = {
    # --- PROGRAM / PREVIEW i stanja (iste u svim temama)
    "pgm": "#e5322d",               # PROGRAM – crveni okvir, klip koji svira
    "pvw": "#26a269",               # PREVIEW – zeleni okvir, spremno
    "paused": "#f6d32d",            # pauzirano, odabir, ručke za uređivanje (žuta)
    "paused_hi": "#ffe666",         # žuta pod mišem
    "multi_select": "#3daee9",      # višestruki odabir kockica
    "now_flash": "#33d17a",         # bljesak »sada svira« / signal u redu
    "ok_text": "#57e389",           # tekst »uključeno / u redu« (FPS, FADE, CONTROL)
    "warn": "#e5a50a",              # upozorenje – nespremljene promjene
    "error_text": "#ff6b6b",        # tekst greške (pogrešna šifra, greška u logu)
    "critical": "#ff3b3b",          # kritično / zaustavi sve
    "vv_orange": "#bc5a34",         # narančasta aplikacije (i za ručno crtane dijelove)
    "vv_orange_hi": "#cd6c45",      # narančasta – svjetlija
    "vv_orange_fg": "#fff6ee",      # tekst na narančastoj
    "brand_orange": "#e95420",      # obrub logo prozora (boja slova V u logu)
    # --- Tipke u boji (prozor izlaza, potvrde)
    "green": "#26a269",             # zelena tipka (SPREMI u izlazu, uključeno)
    "green_hover": "#2ec27e",       # zelena – hover
    "green_pressed": "#1f8a58",     # zelena – pritisnuto
    "yellow": "#f6d32d",            # žuta tipka (ODUSTANI), tekst #000000
    "yellow_hover": "#f8e45c",      # žuta – hover
    "yellow_pressed": "#e5a50a",    # žuta – pritisnuto
    "red": "#e01b24",               # crvena tipka (ZATVORI), crveni obrub prozorčića, lokot
    "red_hover": "#f02d36",         # crvena – hover
    "red_pressed": "#c01c28",       # crvena – pritisnuto
    "destructive": "#c01c28",       # UKLONI / obriši (destructive-action)
    "destructive_pressed": "#a51d2d",# destructive – pritisnuto
    "red_disabled": "#4a2427",      # crvena – onemogućena
    "off_bg": "#2b2f38",            # onemogućena / siva tipka
    "off_fg": "#6b7079",            # tekst onemogućene tipke
    "rec_on": "#d42b22",            # REC – snima
    "rec_count": "#c46a0c",         # REC – odbrojavanje
    "header_btn": "#3a3c41",        # tipke u gornjoj traci (REC, lokot, snimka)
    "header_btn_hover": "#4a4d53",  # tipke gornje trake – hover
    # --- Kockice klipova, layeri, multiview
    "tile_bg": "#000000",           # pozadina kockice
    "tile_empty_bg": "#0d0f12",     # prazna kockica
    "tile_border": "#2b2f38",       # obrub kockice / okvir monitora
    "tile_border_hover": "#5b6270", # obrub pod mišem
    "tile_title": "#262a31",        # naslovni rub kockice, tipke layera
    "tile_title_hover": "#343943",  # naslovni rub – hover
    "tile_title_empty": "#15171b",  # naslovni rub prazne kockice, staza klizača kockica
    "tile_num": "#d8dbe0",          # broj klipa (tekst #000000)
    "tile_num_empty": "#3a3f48",    # broj prazne kockice
    "tile_drag": "#1b1e23",         # povlačenje / tamna tipka
    "tile_noimg_top": "#1d2633",    # kockica bez sličice – gradijent gore
    "tile_noimg_bottom": "#12161d", # kockica bez sličice – gradijent dolje
    "scroll_handle": "#2e3135",     # ručka klizača kockica (hover: obrub #bc5a34)
    "mv_area": "#0b0c0e",           # pozadina multiviewa
    "btn_hover_dark": "#3a404a",    # hover tamnih tipki (stupci, blackout, kartice OUTPUT)
    "checker_a": "#5a5a5a",         # šahovnica prozirnosti – svijetlo polje
    "checker_b": "#3c3c3c",         # šahovnica prozirnosti – tamno polje
    "screen_edge": "#3d9bff",       # rubovi ekrana u odzumiranom previewu
    # --- Boje oznaka (kockice, projekti, ekrani) – paleta za odabir
    "tag_none": "#5e5c64",          # bez boje
    "tag_red": "#e01b24",           # crvena (tekst #ffffff)
    "tag_orange": "#ff7800",        # narančasta (tekst #1a1000)
    "tag_yellow": "#f6d32d",        # žuta (tekst #1a1600)
    "tag_green": "#33d17a",         # zelena (tekst #04210f)
    "tag_cyan": "#33c7de",          # cijan (tekst #031c21)
    "tag_blue": "#3584e4",          # plava (tekst #ffffff)
    "tag_purple": "#c061cb",        # ljubičasta (tekst #ffffff)
    "tag_pink": "#ff4fa3",          # roza (tekst #ffffff)
    "screen_orange": "#e66100",     # ekrani / izlazi – tamnija narančasta (OUTPUT, mozaik)
    # --- Pokretanje, prezentacija, Stream Deck, log
    "startup_veil": "#0e0f11",      # pozadina iza loga i odabira projekta
    "startup_box": "#1a1b1e",       # prozor odabira projekta
    "presenter_panel": "#1c1e23",   # prezentacija – panel
    "presenter_fg": "#f2f2f2",      # prezentacija – tekst
    "presenter_dim": "#8f949c",     # prezentacija – prigušeno
    "presenter_next": "#3d79b8",    # prezentacija – sljedeći slajd
    "presenter_notes": "#5fb998",   # prezentacija – bilješke
    "deck_accent": "#f05a28",       # Stream Deck – naglasak
    "deck_empty": "#0c0c0d",        # Stream Deck – prazna tipka
    "log_debug": "#7d8590",         # log – debug
    "log_info": "#d6d9de",          # log – info
    "log_warning": "#f0b429",       # log – upozorenje
    "log_error": "#ff6b6b",         # log – greška
    "log_critical": "#ff3b3b",      # log – kritično
}

# paleta za tekst / timer / efekte (redom kao u aplikaciji)
PALETA = [
    ("#ffffff", "bijela"),
    ("#000000", "crna"),
    ("#808080", "siva"),
    ("#e01b24", "crvena"),
    ("#ff7800", "narančasta"),
    ("#f6d32d", "žuta"),
    ("#33d17a", "zelena"),
    ("#33c7de", "cijan"),
    ("#3584e4", "plava"),
]
