package com.sportmatch.ui.viewmodel

import io.github.jan.supabase.exceptions.RestException
import java.io.IOException

internal fun userError(
    error: Throwable,
    fallback: String,
    booking: Boolean = false,
    includeServerDetails: Boolean = false
): String {
    val details = generateSequence(error) { it.cause }
        .flatMap { throwable ->
            sequenceOf(
                throwable.message,
                (throwable as? RestException)?.error,
                (throwable as? RestException)?.description
            )
        }
        .filterNotNull()
        .distinct()
        .joinToString(" ")
    if (error is RestException || booking || includeServerDetails) {
        knownMessages.firstOrNull { (marker, _) ->
            details.contains(marker) && (booking || marker != "23505")
        }?.let { return it.second }
        if (booking || includeServerDetails) {
            safeServerDetails(details)?.let { serverDetails ->
                return if (booking) {
                    "Сервер отклонил бронирование: $serverDetails"
                } else {
                    "Сервер отклонил запрос: $serverDetails"
                }
            }
        }
    }
    return if (error is IOException) {
        error.message?.takeIf { it in safeIoMessages }
            ?: "Не удалось связаться с сервером. Проверьте соединение и повторите попытку."
    } else {
        fallback
    }
}

internal fun safeServerDetails(details: String): String? {
    val sanitized = details
        .replace(Regex("(?i)Bearer\\s+\\S+"), "Bearer [скрыто]")
        .replace(Regex("(?i)(apikey|api_key|access_token|refresh_token)(\\s*[=:]\\s*)\\S+"), "$1$2[скрыто]")
        .replace(Regex("https?://\\S+"), "[адрес скрыт]")
        .filterNot { it.isISOControl() }
        .trim()
        .take(240)
    return sanitized.takeIf { it.isNotBlank() }
}

private val safeIoMessages = setOf(
    "Выбранный файл пуст.",
    "Файл чека слишком большой."
)

private val knownMessages = listOf(
    "User already registered" to "Профиль с таким никнеймом уже существует. Нажмите «Войти».",
    "Invalid login credentials" to
        "Профиль с таким никнеймом не найден или PIN неверен. Если профиля ещё нет, нажмите «Регистрация».",
    "Email not confirmed" to "Вход по PIN не активирован. Обратитесь к владельцу приложения.",
    "Unable to validate email address" to "Проверьте правильность email.",
    "profiles_nickname_normalized_key" to
        "Профиль с таким никнеймом уже существует. Выберите другой никнейм.",
    "Password should be at least" to "Пароль должен содержать не менее 6 символов.",
    "over_email_send_rate_limit" to "Письмо отправляется слишком часто. Попробуйте позже.",
    "Unsupported provider" to "Вход через Google не включён в настройках Supabase Auth.",
    "Provider is not enabled" to "Вход через Google не включён в настройках Supabase Auth.",
    "Invalid JWT" to "Google отклонил токен. Проверьте OAuth Client ID в настройках Supabase.",
    "unique_user_game" to "Вы уже записаны на эту игру.",
    "23505" to "Вы уже записаны на эту игру.",
    "Authentication required" to "Войдите в аккаунт, чтобы продолжить.",
    "Choose one or two participant slots" to "Выберите одно или два места.",
    "A linked friend must occupy the second slot" to "Для друга по ID выберите формат «Я + Друг» без текстового имени гостя.",
    "Enter the guest name or a valid player ID" to "Введите имя гостя или корректный ID игрока.",
    "Game registration is closed" to "Запись на эту игру уже закрыта.",
    "You already joined this game" to "Вы уже записаны на эту игру.",
    "You cannot add yourself as a friend" to "Нельзя добавить себя как друга.",
    "Friend profile not found" to "Игрок с таким ID не найден.",
    "This friend is already registered for the game" to "Этот друг уже записан на игру.",
    "Not enough free slots for this booking" to "Для выбранного формата не хватает свободных мест.",
    "PGRST202" to "Функция бронирования не найдена в Supabase. Примените актуальные миграции.",
    "Could not find the function public.create_match_booking" to
        "Функция бронирования не найдена в Supabase. Примените миграцию 013.",
    "Cannot change format or team count" to
        "Нельзя изменить формат или количество команд после регистрации команд, формирования расписания или внесения результатов.",
    "tournament_registrations_user_active_uidx" to "Вы уже подали заявку на этот турнир.",
    "tournament_registrations_team_active_uidx" to "Команда с таким названием уже подана на этот турнир.",
    "game_payments_receipt_hash_uidx" to "Этот чек уже был использован.",
    "Receipt is required" to "Прикрепите чек об оплате.",
    "Receipt is missing" to "У заявки нет чека.",
    "Tournament is full" to "Все места в турнире заняты.",
    "Registration is closed" to "Набор команд в этот турнир закрыт.",
    "No free team slots" to "В турнире нет свободных слотов.",
    "Team slot is already taken" to "Этот слот уже занят. Выберите другой свободный слот.",
    "Invalid team slot" to "Выбранного слота нет в этом турнире.",
    "Tournament registration deadline passed" to "Срок регистрации в этот турнир уже закончился.",
    "tournament_registrations_slot_active_uidx" to "Этот слот уже занят. Выберите другой свободный слот.",
    "Registration is not pending" to "Эта заявка уже обработана.",
    "Game is not open for booking" to "Запись на эту игру недоступна.",
    "is not pending" to "Эта заявка уже обработана.",
    "Only the owner" to "Это действие доступно только владельцу.",
    "row-level security" to "Недостаточно прав для этого действия. Войдите в аккаунт и повторите попытку.",
    "permission denied" to "Недостаточно прав для этого действия. Примените последнюю миграцию Supabase.",
    "Only the game creator" to "Оплату участия подтверждает только организатор игры.",
    "Only the organizer can choose winners after the match is completed" to
        "Победителей может отметить только организатор завершённой игры.",
    "Winners must be confirmed match participants" to
        "Выбрать можно только участников с подтверждённой бронью."
)
