import { createRoot } from 'react-dom/client'
import AdminApp from './AdminApp'
import { I18nProvider } from '../i18n'
import { NotificationProvider } from '../shared/components/Notification'
import { ColorModeProvider } from '../theme'
import '@fontsource-variable/public-sans';
import 'simplebar-react/dist/simplebar.min.css';
import '../styles.css'

// 管理控制台独立入口：与用户端 SPA（/src/main.tsx）完全分离的代码域。
createRoot(document.getElementById('app')!).render(
  <ColorModeProvider>
    <I18nProvider>
      <NotificationProvider>
        <AdminApp />
      </NotificationProvider>
    </I18nProvider>
  </ColorModeProvider>,
)
