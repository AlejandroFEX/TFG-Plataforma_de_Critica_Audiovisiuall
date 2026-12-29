import { useState } from 'react'
import { Navigate, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { changePassword, deleteAccount } from '../api/auth'

function errorText(err, fallback) {
  const data = err.response?.data
  return data?.errors ? Object.values(data.errors).join('. ') : data?.message || fallback
}

/** Ajustes de la cuenta: cambiar la contraseña y eliminar la cuenta. */
export default function SettingsPage() {
  const { user, logoutUser } = useAuth()
  const navigate = useNavigate()

  const [pw, setPw] = useState({ current: '', next: '', repeat: '' })
  const [pwMsg, setPwMsg] = useState(null) // { ok, text }
  const [pwBusy, setPwBusy] = useState(false)

  const [confirm, setConfirm] = useState('')
  const [delMsg, setDelMsg] = useState(null)
  const [delBusy, setDelBusy] = useState(false)

  if (!user) return <Navigate to="/login" replace />

  async function submitPassword(e) {
    e.preventDefault()
    setPwMsg(null)
    if (pw.next !== pw.repeat) {
      setPwMsg({ ok: false, text: 'Las contraseñas nuevas no coinciden' })
      return
    }
    setPwBusy(true)
    try {
      await changePassword(pw.current, pw.next)
      setPw({ current: '', next: '', repeat: '' })
      setPwMsg({ ok: true, text: 'Contraseña actualizada' })
    } catch (err) {
      setPwMsg({ ok: false, text: errorText(err, 'No se pudo cambiar la contraseña') })
    } finally {
      setPwBusy(false)
    }
  }

  async function submitDelete(e) {
    e.preventDefault()
    setDelMsg(null)
    if (!window.confirm('Se borrará tu cuenta y todas tus recomendaciones. ¿Continuar?')) return
    setDelBusy(true)
    try {
      await deleteAccount(confirm)
      logoutUser()
      navigate('/login')
    } catch (err) {
      setDelMsg(errorText(err, 'No se pudo eliminar la cuenta'))
      setDelBusy(false)
    }
  }

  return (
    <div className="page max-w-xl">
      <h1 className="mb-6 text-4xl font-semibold">Ajustes de la cuenta</h1>

      <section className="panel mb-8 p-6">
        <h2 className="mb-4 text-xl font-semibold">Cambiar contraseña</h2>
        {pwMsg && (
          <div className={`mb-4 ${pwMsg.ok ? 'rounded-md bg-gem-soft px-3 py-2 text-sm text-gem' : 'alert-error'}`}>
            {pwMsg.text}
          </div>
        )}
        <form onSubmit={submitPassword} className="space-y-4">
          <label className="block">
            <span className="mb-1 block text-sm font-medium">Contraseña actual</span>
            <input type="password" required value={pw.current} autoComplete="current-password"
              onChange={e => setPw({ ...pw, current: e.target.value })} className="input" />
          </label>
          <label className="block">
            <span className="mb-1 block text-sm font-medium">Contraseña nueva</span>
            <input type="password" required minLength={8} maxLength={72} value={pw.next}
              autoComplete="new-password"
              onChange={e => setPw({ ...pw, next: e.target.value })} className="input" />
            <span className="mt-1 block text-xs text-ink-faint">Mínimo 8 caracteres.</span>
          </label>
          <label className="block">
            <span className="mb-1 block text-sm font-medium">Repite la contraseña nueva</span>
            <input type="password" required value={pw.repeat} autoComplete="new-password"
              onChange={e => setPw({ ...pw, repeat: e.target.value })} className="input" />
          </label>
          <button type="submit" disabled={pwBusy} className="btn btn-primary">
            {pwBusy ? 'Guardando…' : 'Cambiar contraseña'}
          </button>
        </form>
      </section>

      <section className="panel p-6">
        <h2 className="mb-2 text-xl font-semibold text-danger">Eliminar cuenta</h2>
        <p className="mb-4 text-sm text-ink-soft">
          Se borrarán tu perfil, tus recomendaciones y tus valoraciones. Las valoraciones que
          hiciste a otros críticos se retiran y sus Critic Points se recalculan. No se puede
          deshacer.
        </p>
        {delMsg && <div className="alert-error mb-4">{delMsg}</div>}
        <form onSubmit={submitDelete} className="space-y-4">
          <label className="block">
            <span className="mb-1 block text-sm font-medium">Escribe tu contraseña para confirmar</span>
            <input type="password" required value={confirm} autoComplete="current-password"
              onChange={e => setConfirm(e.target.value)} className="input" />
          </label>
          <button type="submit" disabled={delBusy || !confirm} className="btn btn-secondary text-danger">
            {delBusy ? 'Eliminando…' : 'Eliminar mi cuenta'}
          </button>
        </form>
      </section>
    </div>
  )
}
