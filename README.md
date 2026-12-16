# Galactic Polowy — aplikacja na Androida (programowanie pilotów GPROG)

Prosta aplikacja do **programowania pilotów DTM Galactic w terenie**, z programatorem GPROG
podłączonym do telefonu przez przejściówkę USB-C ↔ USB-A (OTG). Bez roota.

## Co potrafi
- **Programuj pilota** — wpisujesz kod Galactic (4 znaki), bank, przycisk, kanał → programujesz.
- **Odczytaj numer seryjny** — przytrzymujesz przycisk w pilocie, apka odczytuje serial.
- **Szukaj w bazie** — wyszukuje obiekt w kopii `galactic.db` i podstawia kod/bank/przycisk/kanał.
- **Log na ekranie** — widać każdy krok; przyda się przy pierwszym uruchomieniu USB.

Baza (`app/src/main/assets/galactic.db`) to kopia z dnia budowy — do odświeżenia podmień ten plik
i zbuduj apkę ponownie.

## Sprzęt
- Telefon z Androidem i obsługą **USB-OTG** (host).
- Przejściówka **USB-C (telefon) ↔ USB-A żeńskie (OTG)** — wtykasz w nią wtyk GPROG.

## Jak zbudować .apk przez GitHub (bez instalowania narzędzi)

1. Załóż darmowe konto na **github.com** (jeśli nie masz).
2. Utwórz nowe, **prywatne** repozytorium, np. `galactic-field` (bez README, bez .gitignore).
3. Wgraj do niego pliki tego projektu. Najprościej przez **GitHub Desktop** (GUI) albo komendy git:
   ```
   cd galactic-field
   git init
   git add .
   git commit -m "Galactic Polowy v1"
   git branch -M main
   git remote add origin https://github.com/TWOJ_LOGIN/galactic-field.git
   git push -u origin main
   ```
   > Ważne: musi trafić też ukryty folder `.github/` (to on uruchamia budowanie).
4. Wejdź w repo → zakładka **Actions**. Zobaczysz uruchomiony „Build APK". Poczekaj ~3–5 min.
5. Po zielonym ptaszku wejdź w ten przebieg → sekcja **Artifacts** → pobierz **GalacticPolowy-apk**
   (to zip z plikiem `.apk` w środku).

Gdyby build nie ruszył sam: Actions → „Build APK" → **Run workflow**.

## Instalacja na telefonie
1. Skopiuj `.apk` na telefon i otwórz.
2. Android poprosi o zgodę na **instalację z nieznanych źródeł** — pozwól dla przeglądarki/menedżera plików.
3. Zainstaluj, uruchom, podłącz GPROG przez OTG, kliknij **„Połącz GPROG"** i potwierdź dostęp.

## Przy pierwszym uruchomieniu / problemach
- Log widać na dole ekranu. Pełny log jest też w pliku:
  `Android/data/pl.galactic.field/files/galactic_log.txt` (dostępny po podłączeniu telefonu do PC).
- Jeśli „Nie znaleziono GPROG" — sprawdź przejściówkę OTG (czy telefon w ogóle widzi urządzenia USB).
- Jeśli połączenie jest, ale programowanie nie przechodzi — zrób zrzut ekranu z logiem; różne telefony
  mają drobne różnice w obsłudze USB-HID i może być potrzebna 1 poprawka.
