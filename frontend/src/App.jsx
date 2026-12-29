import { Routes, Route, Navigate, Link } from 'react-router-dom'
import Navbar from './components/Navbar'
import LoginPage from './pages/LoginPage'
import RegisterPage from './pages/RegisterPage'
import FeedPage from './pages/FeedPage'
import SearchPage from './pages/SearchPage'
import RankingPage from './pages/RankingPage'
import ProfilePage from './pages/ProfilePage'
import TitlePage from './pages/TitlePage'
import OnboardingPage from './pages/OnboardingPage'
import SettingsPage from './pages/SettingsPage'

function NotFound() {
  return (
    <div className="page py-24 text-center">
      <h1 className="mb-2 text-3xl font-semibold">Página no encontrada</h1>
      <Link to="/feed" className="text-gem hover:underline">Volver al feed</Link>
    </div>
  )
}

export default function App() {
  return (
    <div className="flex min-h-screen flex-col">
      <Navbar />
      <main className="flex-1">
        <Routes>
          <Route path="/" element={<Navigate to="/feed" />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/onboarding" element={<OnboardingPage />} />
          <Route path="/feed" element={<FeedPage />} />
          <Route path="/search" element={<SearchPage />} />
          <Route path="/ranking" element={<RankingPage />} />
          <Route path="/settings" element={<SettingsPage />} />
          <Route path="/profile/:id" element={<ProfilePage />} />
          <Route path="/title/:type/:tmdbId" element={<TitlePage />} />
          <Route path="*" element={<NotFound />} />
        </Routes>
      </main>
      <footer className="mx-auto w-full max-w-3xl px-4 py-8 text-center text-xs text-ink-faint">
        Este producto utiliza la API de TMDB pero no está respaldado ni certificado por TMDB.
      </footer>
    </div>
  )
}
