 # SportMatch PWA

Мобильный веб-клиент для текущего Supabase-проекта SportMatch. Реализованы открытые игры, запись на матч «Только я» / «Я + Друг», список турниров и вход по существующим никнейму и PIN.

## Запуск

1. Создайте `pwa/.env.local` на основе `.env.example`.
2. Заполните `VITE_SUPABASE_URL` и `VITE_SUPABASE_ANON_KEY` значениями текущего проекта Supabase.
3. Из папки `pwa/` выполните `npm install`, затем `npm run dev`.

Используйте только публичный anon key. Ключ `service_role` нельзя помещать во frontend или `.env.local`.

Production build: `npm run build`. Для публикации PWA нужен HTTPS; локальная разработка на localhost также поддерживает service worker.

- [@vitejs/plugin-react](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react) uses [Oxc](https://oxc.rs)
- [@vitejs/plugin-react-swc](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react-swc) uses [SWC](https://swc.rs/)

## React Compiler

The React Compiler is not enabled on this template because of its impact on dev & build performances. To add it, see [this documentation](https://react.dev/learn/react-compiler/installation).

## Expanding the Oxlint configuration

If you are developing a production application, we recommend enabling type-aware lint rules by installing `tsrs` and editing `.oxlintrc.json`:

```json
{
  "$schema": "./node_modules/oxlint/configuration_schema.json",
  "plugins": ["react", "typescript", "oxc"],
  "options": {
    "typeAware": true
  },
  "rules": {
    "react/rules-of-hooks": "error",
    "react/only-export-components": ["warn", { "allowConstantExport": true }]
  }
}
```

See the [Oxlint rules documentation](https://oxc.rs/docs/guide/usage/linter/rules) for the full list of rules and categories.
