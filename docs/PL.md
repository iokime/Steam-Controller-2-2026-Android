# PadOrbit · instrukcja

[Wydanie testowe APK](https://github.com/iokime/Steam-Controller-2-2026-Android/releases/tag/v1.0.0-beta1) · [Prywatność](../PRIVACY.md) · [Zgłoś błąd](https://github.com/iokime/Steam-Controller-2-2026-Android/issues/new/choose)

PadOrbit obsługuje Steam Controller z 2026 roku przez Bluetooth LE. Działa na 64-bitowym Androidzie od wersji 12. Wszystko mieści się w jednym APK. Do instalacji i działania nie potrzebujesz roota, komputera ani drugiej aplikacji. Program nie korzysta z usług dostępności ani z nakładek. Obsługa urządzeń wirtualnych zależy od systemu, profilu użytkownika i gry.

## Pierwsze uruchomienie

1. Jeśli masz inną aplikację, która uruchamia wirtualny kontroler, wyłącz w niej automatyczny start i zatrzymaj trwającą sesję. Jednoczesne połączenie dwóch aplikacji z tym samym padem może powodować podwójne wejścia lub błąd połączenia.
2. Jeśli pad jest już sparowany z telefonem lub tabletem, pozostaw parowanie bez zmian. W przeciwnym razie zacznij od wyłączonego pada. Przytrzymaj **B + R1 + Steam** przez około 5 sekund do drugiego sygnału i podwójnego błysku na niebiesko. Wybierz pad w ustawieniach Bluetooth. Drugi slot, jeśli jest obsługiwany przez firmware, używa **B + L1 + Steam**. Krótsze przytrzymanie wybiera zapamiętane urządzenie.
3. W zakładce **Pad** zezwól na dostęp do urządzeń w pobliżu. Powiadomienia pozwolą zakończyć sesję podczas gry. Wybierz kontroler i użyj **Testuj Bluetooth**. Sprawdź przód i tył, dotyk paneli oraz ruch obu gałek. Jasnozielone pierścienie oznaczają wciśnięcie, a niebieskie znaczniki pokazują dotyk. Test pokazuje dane wyłącznie w PadOrbit.
4. Przed włączeniem trybu Xbox wybierz **Zatrzymaj**. Skróty, podgląd wykresu i instrukcja działają bez ADB.

## Pad Xbox w grach

Debugowanie bezprzewodowe zapewnia aplikacji szeroki dostęp do powłoki Androida. Korzystaj z niego wyłącznie w zaufanej sieci Wi-Fi i na profilu, na którym masz prawo włączać debugowanie. Nie udostępniaj kodu ani zrzutu ekranu z danymi parowania. Jeśli polityka urządzenia blokuje funkcję, pozostań przy teście Bluetooth.

1. W opcjach programisty włącz **Debugowanie bezprzewodowe**. Otwórz ustawienia i PadOrbit obok siebie. Wybierz parowanie urządzenia za pomocą kodu, pozostaw okno otwarte i wprowadź sześć cyfr w PadOrbit. Kliknij **Sparuj PadOrbit**. Aplikacja sama szuka portu na tym urządzeniu.
2. W razie potrzeby wpisz tylko cyfry po dwukropku. **Port parowania** pochodzi z okna z kodem. **Port połączenia** pochodzi z głównego ekranu debugowania. Mogą być różne i mogą się zmieniać. Jeśli pad ukrywa klawiaturę, w ustawieniach klawiatury fizycznej Samsunga włącz wyświetlanie klawiatury ekranowej.
3. Wybierz **Włącz pad Xbox**. Poczekaj na komunikat o wykryciu przez Androida. Naciśnij A i porusz gałką. W podglądzie systemowym sprawdź BUTTON_A i licznik osi. Otwórz grę lub [HardwareTester](https://hardwaretester.com/gamepad) i ponownie naciśnij A w aktywnym oknie. Nie wszystkie gry obsługują urządzenia wirtualne.
4. Opcjonalnie włącz **Automatycznie włączaj Xbox**. Przy kolejnych połączeniach pada Android może wymagać dotknięcia powiadomienia. Po restarcie i zmianie sieci sprawdź debugowanie bezprzewodowe. Zatrzymanie sesji działa do ponownego połączenia. Wyłączenie przełącznika wyłącza też przyszłe uruchomienia.
5. Żeby cofnąć uprawnienia, wyłącz automat, zakończ sesję, usuń klienta PadOrbit z listy sparowanych urządzeń w debugowaniu bezprzewodowym i wyłącz debugowanie. Sam pad można nadal łączyć przez Bluetooth.

## Gładziki i tylne przyciski

W trybie Xbox prawy gładzik steruje kursorem. Klik prawego panelu odpowiada lewemu przyciskowi myszy. Lewy gładzik przewija pionowo, jego klik odpowiada prawemu przyciskowi myszy. Ustaw prędkość w zakresie 25–250%. Gdy urządzenie samo wysyła zdublowane zdarzenia myszy, wyłącz **Mysz w trybie Xbox**. L4, L5, R4 i R5 mają osobne przypisania do przycisków Xbox.

## Martwe strefy

Wybierz **Strefy** i element. LS oraz RS to gałki, L2 i R2 to spusty. Każdy zachowuje własne wartości po ponownym otwarciu aplikacji. W czasie połączenia wykres pokazuje wejście i wynik. Bez pada przeciągnij palcem po wykresie.

- Przy dryfie puść gałkę, sprawdź wartość wejściową i zwiększaj **strefę wewnętrzną** małymi krokami, aż wyjście zatrzyma się na zerze. Zakres wynosi 0–40%.
- Jeśli gra ignoruje początek ruchu, ustaw **kompensację** 0–35%. Zbyt wysoka powoduje skok po wyjściu ze strefy wewnętrznej.
- Jeśli gałka lub spust nie osiąga maksymalnej wartości, ustaw **strefę zewnętrzną** 0–25%. Pełny sygnał pojawi się wcześniej.

Korekta działa na wyjściu Xbox. Nie zmienia pamięci pada ani kursora i nie odzyska informacji utraconej w sprzęcie. Przycisk zerowania przywraca oryginalną charakterystykę wybranego elementu lub wszystkich czterech.

## Skróty i pomoc

Wyszukaj przycisk lub opis, następnie dotknij karty. Grafika pokazuje położenie klawiszy i czas przytrzymania, jeśli ma znaczenie. Sekcja **Steam Input** opisuje domyślne akcje klienta Steam na komputerze. Skróty zależą od profilu i wersji firmware. Zakładka **Dioda** opisuje kolory.

[GitHub Issues](https://github.com/iokime/Steam-Controller-2-2026-Android/issues) to publiczna lista błędów i propozycji zmian. Można ją przeglądać bez konta. Do utworzenia zgłoszenia zaloguj się w GitHub. Podaj wersję PadOrbit, Androida, model sprzętu, kroki i komunikat błędu. Usuń dane prywatne. Wsparcie [Buy Me a Coffee](https://buymeacoffee.com/iokime) jest dobrowolne i nie odblokowuje funkcji.
