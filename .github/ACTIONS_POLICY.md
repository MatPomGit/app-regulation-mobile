# Polityka GitHub Actions

Dla publicznych repozytoriów `app-*` **dopuszcza się GitHub-hosted runners** (np. `ubuntu-latest`) do krótkich, bezpiecznych testów `pull_request` i `push`. Nie ma obowiązku używania runnerów lokalnych. Zanim dodasz CI, sprawdź limity, naliczanie kosztów, uprawnienia oraz izolację środowiska; nie ponosimy dodatkowych wydatków bez autoryzacji.

Szablon zawiera `.github/workflows/quality.yml`: w publicznym repo na GitHub-hosted runner uruchamia instalację przypiętych zależności walidatora, `python scripts/validate_repository.py --phase scaffold`, walidację i budowę MkDocs bez publikacji oraz `python -m unittest discover -s tests -v`. Workflow używa wyłącznie uprawnień `contents: read` i nie wydaje pakietów. Dopiero wynik faktycznego uruchomienia można traktować jako dowód PASS.

Dla niezaufanych PR ustaw `permissions: contents: read` i nie przekazuj sekretów. Nie stosuj uprzywilejowanego `pull_request_target` do wykonywania kodu z forków; nie uruchamiaj niezweryfikowanych zmian na stałych, zaufanych runnerach. Sprzętowe i uprzywilejowane testy wymagają osobnego, autoryzowanego trybu; bez takiego testu status to `NOT_RUN`.

Wydawanie pakietów i publikacja Pages są osobnymi, jawnie zatwierdzonymi operacjami. Zobacz [audyt szablonu](../reviews/2026-11-19-template-audit.md).

## Wymagana reguła ochrony `main`

Przed uznaniem szablonu za gotowy do integracji właściciel musi skonfigurować regułę (Settings → Rules → Rulesets) dla gałęzi domyślnej: **pull request wymagany przed scaleniem**, **minimum jedno zatwierdzenie od innej tożsamości niż autor**, **wymagany status check `Validate scaffold and security`** z workflow `Template quality`, blokowanie usuwania i non-fast-forward. Należy ograniczyć `bypass_mode=always` do zatwierdzonych wyjątków i unikać samodzielnego omijania kontroli przez automatyzacje. Przed włączeniem required checks potwierdź dokładną nazwę checka i jego dostępność na gałęzi.

Weryfikacja administracyjna wymaga negatywnego testu odrzuconego scalenia PR z niezaliczonym/niewykonanym CI oraz bez zatwierdzenia. Sam plik YAML, zielony workflow i zatwierdzenie przez tego samego autora **nie są egzekwowaniem ochrony**. Jeśli plan lub uprawnienia uniemożliwiają poprawną konfigurację, odnotuj `GATE_UNENFORCED / HOLD`; nie oznaczaj bramki jako zakończonej. Zmiana ustawień GitHub nie może być zastąpiona commitem w repozytorium.

Storage: follow AGENTS.md. Manual engineering export requires explicit per-run approval, first attempt, maximum 100 MiB total, retention 1 day. No publication or default cloud storage.

## Polityka przechowywania danych (v1.0.1)

Zero-spend. Maks. 5 nowych śledzonych plików na PR bez osobnej zgody. Nie commituj buildów, cache, logów, zrzutów, duplikatów ani tymczasowych wyników. Zachowuj źródła i dowody naukowe; duże lub chronione dane w zatwierdzonym magazynie lokalnym, bez automatycznego usuwania. Domyślnie zakaz uploadu Actions artifacts, cache, release assets oraz zrzutów/filmów/trace Playwright. Standardowe wyjątki wymagają osobnej zgody na run po potwierdzeniu salda poniżej 75%, retencji 1 dzień i limitu 10 MiB łącznie; Pages 50 MiB, instalatory 100 MiB. Jedyny aktualny wyjątek: ręczny eksport APK/AAB, `export-packages=true` i `storage-approved=true`, pierwsza próba run, 100 MiB łącznie z sumami kontrolnymi; brak publikacji. Nieznane saldo blokuje upload. Zgoda to deklaracja, nie pomiar. Walidator odrzuca standardowe operacje uploadu/cache poza kontrolowanym wyjątkiem. Skan statyczny nie zastępuje kontroli skryptów i rozliczeń. Raportuj liczbę nowych plików i wyjątki.
