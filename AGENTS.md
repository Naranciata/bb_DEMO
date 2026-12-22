# AGENTS.md — bb_DEMO

## Panoramica
Gestionale B&B DEMO:
- **Frontend statico** (radice): `index.html`, `admin.html`, `admin.js`, `script.js`, `stile.css`, `mappa.js`, `demo-chat.js` su `http://127.0.0.1:5500`.
- **Backend Java** (`backend/`): `com.bbdemo.ApiServer`, Maven (`backend/pom.xml`), su `http://localhost:8000`.
- **Database**: MariaDB locale su `jdbc:mariadb://localhost:3306/bb_demo`.

## Comandi principali
- **Avvio backend:** `./backend/run-local.sh`
- **Test backend:** `./backend/run-local.sh --test` (oppure `mvn -f backend/pom.xml test`)
- **Verifica porte:** `ss -tulpn | grep -E "3306|8000"`

## Regole obbligatorie prima di lavorare
1. Leggi le skill pertinenti in `.skills/` prima di modificare file.
2. Controlla `git status` e non sovrascrivere modifiche non committate di altri agenti.
3. Non leggere, stampare né committare `Password DBserver` o altri file di credenziali locali.
4. Non cambiare porte (`5500`, `8000`, `3306`) o la struttura di `backend/run-local.sh` senza richiesta esplicita.
5. Mantieni le modifiche minime e mirate al task; niente refactoring fuori ambito.
