# PadOrbit · przygotowanie Google Play

Wersja 1.0.0-beta1, kod 1, pakiet `io.github.iokime.padorbit`. Zalecany pierwszy etap to test wewnętrzny. Konto konsoli i wpis aplikacji pozostają po stronie wydawcy. Materiały nie potwierdzają akceptacji przez Google.

## Pakiet i opis

1. Zbuduj podpisany AAB zgodnie z [instrukcją](../README.md#build). Wariant domyślny nie zawiera przycisku wpłaty. Nie przekazuj parametru `-Pdistribution=github` przy budowie na Play. Dobrowolne wsparcie poza sklepem wymaga oceny przepływu płatności, w tym tego, ile środków trafia do twórcy i czy otrzymuje się cyfrowe korzyści. [Zasady płatności](https://support.google.com/googleplay/android-developer/answer/10281818?hl=en-EN)
2. Przy konfiguracji Play App Signing zdecyduj, czy instalacje z GitHub i Play mają aktualizować się wzajemnie. Różne certyfikaty podpisu aplikacji przy tym samym identyfikatorze uniemożliwiają zwykłą aktualizację między kanałami. Klucz przesyłania może być inny niż klucz podpisu aplikacji. Zabezpiecz kopie kluczy i haseł poza repozytorium. Zwiększaj versionCode w każdym następnym wydaniu. [Podpisywanie](https://developer.android.com/studio/publish/app-signing)
3. Ustaw aplikację bezpłatną w kategorii Narzędzia. Zweryfikuj nazwę dewelopera, prawa do grafik i oznaczeń. Dodaj **publiczny e-mail pomocy**. [Wymagany kontakt](https://support.google.com/googleplay/android-developer/answer/113477?hl=en). Strona pomocy to [GitHub Issues](https://github.com/iokime/Steam-Controller-2-2026-Android/issues). Jako politykę prywatności podaj [publiczny dokument PadOrbit](https://github.com/iokime/Steam-Controller-2-2026-Android/blob/main/PRIVACY.md). Sprawdź anonimowy dostęp i zgodność danych wydawcy. Tekst działa też offline w aplikacji.
4. W folderze [store](../store) są ikona 512 × 512, baner 1024 × 500, pliki tekstowe i cztery zrzuty 1080 × 2160 na język. Zrzuty przedstawiają ekrany Compose z testów Robolectric na Androidzie 15, z demonstracyjną strefą 12%. Nie przedstawiają fizycznie podłączonego pada. Przed publikacją porównaj je z wersją produkcyjną na telefonie i tablecie. [Wymagania materiałów](https://support.google.com/googleplay/android-developer/answer/9866151)
5. Sprawdź [wymagany docelowy poziom API](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en) i [obsługę stron 16 KB](https://developer.android.com/guide/practices/page-sizes). Projekt ma target 36, minimum 31, arm64-v8a i x86_64. Po wysłaniu sprawdź raport testów wstępnych w konsoli.

## Deklaracje do sprawdzenia w konsoli

- Bez reklam, logowania, tworzenia kont ani płatnego odblokowania. Wypełnij ankiety klasyfikacji treści, odbiorców, wymagań testów zamkniętych właściwych dla konta i dostępu do aplikacji. Sprawdź dodatkowe wymagania regionalne.
- **Bezpieczeństwo danych**. Wstępna ocena dla tego wydania to brak zbierania danych osobowych przez wydawcę i brak udostępniania ich partnerom. Obsługa sparowanych urządzeń, ustawień i danych wejściowych odbywa się lokalnie. Sprawdź biblioteki, zapytania mDNS w sieci lokalnej i dobrowolne przejścia do usług zewnętrznych. Ponów ocenę przy każdej zmianie zależności. [Formularz bezpieczeństwa danych](https://support.google.com/googleplay/android-developer/answer/10787469)
- **Usługa pierwszoplanowa**. Typ `connectedDevice`. PadOrbit utrzymuje ciągły kontakt z wybranym padem Bluetooth LE podczas aktywnej sesji. Przerwanie usługi zatrzymałoby sygnał w trakcie gry. Użytkownik rozpoczyna sesję lub sam włącza ponowne połączenie. Może ją zatrzymać z powiadomienia i w aplikacji. [Deklaracja i film demonstracyjny](https://support.google.com/googleplay/android-developer/answer/13392821?hl=en).
- **Nagranie dla recenzenta**. Nagraj na fizycznym urządzeniu wybór i połączenie z padem, uruchomienie testu, reakcję przycisków, przejście do innej aplikacji, widoczne powiadomienie i zatrzymanie sesji. Pokaż też dobrowolne uruchomienie trybu Xbox i cofnięcie dostępu. Wytnij kody parowania, nazwy sieci, adresy i powiadomienia prywatne. Podaj recenzentowi działający link do filmu.
- **Dostęp do urządzenia**. Opisz wprost opcjonalne ADB, tworzenie wejścia i zakres uprawnień. Zweryfikuj zgodność z [zasadami dotyczącymi urządzeń i sieci](https://support.google.com/googleplay/android-developer/answer/16559646?hl=en). Samo ograniczenie listy uprawnień nie przesądza o wyniku weryfikacji. Przed publikacją przejrzyj ostrzeżenia Android Lint o TLS w LibADB i Bouncy Castle. Połączenia ADB ograniczono do pętli zwrotnej. Nie rozszerzaj ich na inne hosty.

## App access · proposed reviewer instructions

No account or subscription. Open Shortcuts, expand the first entry and inspect the diagram. Open Zones and drag the graph without hardware. For live input, pair a 2026 Steam Controller in Android Bluetooth settings, grant Nearby devices access, select it in Controller and tap Test Bluetooth. Press A and move a stick, then tap Stop.

For optional Xbox mode use a profile that allows Developer options, trusted Wi-Fi and Wireless debugging. Pair PadOrbit with the same device using Android’s six-digit pairing code. Start Xbox pad and watch the Android input preview. The app opens the local system uinput utility through the paired ADB connection to register a virtual gamepad and an optional mouse. Stop from the notification, forget the pairing and disable Wireless debugging after review. Auto-start on controller reconnect is optional.

## Testy sprzętowe przed produkcją

- Galaxy S24 Ultra oraz Galaxy Tab S9 Ultra, oba języki, obrót, podział ekranu, powiększony tekst i klawiatura fizyczna.
- Odmowa i cofnięcie dostępu do Bluetooth, brak powiadomień, ograniczony profil, zmiana sieci, restart i ręczny port.
- Wszystkie przyciski i dotyk, płynność prawego gładzika, przewijanie lewym, oba kliki, L4/L5/R4/R5, pełny zakres gałek i spustów. Potwierdź zachowanie po resecie stref.
- Sprawdź grę oraz HardwareTester po ponownym naciśnięciu A w aktywnym oknie. Rozłącz kontroler przy wciśniętym przycisku i sprawdź usunięcie myszy i kontrolera. Powtórz z automatem włączonym i wyłączonym.
