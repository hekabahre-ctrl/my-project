import React, { useState, useEffect, useRef } from 'react';
import { initializeApp } from 'firebase/app';
import { 
  getFirestore, 
  collection, 
  doc, 
  setDoc, 
  onSnapshot,
  updateDoc
} from 'firebase/firestore';
import { 
  getAuth, 
  signInAnonymously, 
  signInWithCustomToken, 
  onAuthStateChanged 
} from 'firebase/auth';

// --- Firebase Configuration ---
const firebaseConfig = JSON.parse(__firebase_config);
const app = initializeApp(firebaseConfig);
const auth = getAuth(app);
const db = getFirestore(app);
const appId = typeof __app_id !== 'undefined' ? __app_id : 'hassan-bahre-edu';

// قائمة المسؤولين (Admins)
const ADMINS = [
  {
    name: "إبراهيم حسن عبدالرحمن",
    phone: "01285304740",
    parentPhone: "01110922801",
    email: "hekabahre@gmail.com",
    grade: "رياضيات متقدمة"
  },
  {
    name: "حسن عبدالرحمن اسماعيل",
    phone: "01110922801",
    parentPhone: "01017650327",
    email: "hassan.bahre@gmail.com",
    grade: "هندسة وتحليل"
  }
];

const DEFAULT_COURSES = {
  'fd': { title: 'كورس التأسيس الشامل', lessons: [{ name: 'مقدمة الكورس', url: 'https://www.youtube.com/embed/VR_rbS62zAU' }], img: 'https://images.unsplash.com/photo-1518133910546-b6c2fb7d79e3?q=80&w=400' },
  'prep1': { title: 'الصف الأول الإعدادي', lessons: [], img: 'https://images.unsplash.com/photo-1509228468518-180dd482180c?q=80&w=400' },
  'prep2': { title: 'الصف الثاني الإعدادي', lessons: [], img: 'https://images.unsplash.com/photo-1635070041078-e363dbe005cb?q=80&w=400' },
  'prep3': { title: 'الصف الثالث الإعدادي', lessons: [], img: 'https://images.unsplash.com/photo-1453733190371-0a9bedd82893?q=80&w=400' }
};

export default function App() {
  const [user, setUser] = useState(null);
  const [initialLoading, setInitialLoading] = useState(true);
  const [navLoading, setNavLoading] = useState(false);
  const [courses, setCourses] = useState(DEFAULT_COURSES);
  const [view, setView] = useState('home'); 
  const [activeCourseId, setActiveCourseId] = useState(null);
  const [currentLesson, setCurrentLesson] = useState(null);
  const [showLogin, setShowLogin] = useState(false);
  const [showAdminModal, setShowAdminModal] = useState(false);
  const [message, setMessage] = useState('');
  const [allStudents, setAllStudents] = useState([]);
  
  // حالات الدردشة العائمة
  const [isChatOpen, setIsChatOpen] = useState(false);
  const [chatStep, setChatStep] = useState(0); // 0: البداية، 1: الرد الأول، 2: الرد الثاني، 3: الرد الثالث
  const [chatMessages, setChatMessages] = useState([]);
  const [studentInput, setStudentInput] = useState('');
  const chatEndRef = useRef(null);

  const [loginData, setLoginData] = useState({
    fullName: '',
    studentPhone: '',
    parentPhone: '',
    email: '',
    grade: ''
  });
  
  const [adminLessons, setAdminLessons] = useState([]);

  const scrollToBottom = () => {
    chatEndRef.current?.scrollIntoView({ behavior: "smooth" });
  };

  useEffect(() => {
    if (isChatOpen) scrollToBottom();
  }, [chatMessages, isChatOpen]);

  // منطق ردود الدردشة
  useEffect(() => {
    if (isChatOpen && chatStep === 0) {
      setTimeout(() => {
        setChatMessages([{ sender: 'bot', text: 'أهلاً بك! إزاي أقدر أساعدك؟' }]);
        setChatStep(1);
      }, 500);
    }
  }, [isChatOpen]);

  const handleSendMessage = (e) => {
    e.preventDefault();
    if (!studentInput.trim()) return;

    const newMessages = [...chatMessages, { sender: 'user', text: studentInput }];
    setChatMessages(newMessages);
    const lastInput = studentInput;
    setStudentInput('');

    // الرد الثاني بعد أول رسالة من الطالب
    if (chatStep === 1) {
      setTimeout(() => {
        setChatMessages(prev => [...prev, { sender: 'bot', text: 'ممكن تتواصل مع المستر هيساعدك فوراً.' }]);
        setChatStep(2);
      }, 1000);
    } 
    // الرد الثالث بعد ثاني رسالة من الطالب
    else if (chatStep === 2) {
      setTimeout(() => {
        setChatMessages(prev => [...prev, { sender: 'bot', text: 'رقم المستر: 01285304740' }]);
        setChatStep(3);
      }, 1000);
    }
  };

  const navigateTo = (newView) => {
    setNavLoading(true);
    setTimeout(() => {
      setView(newView);
      setNavLoading(false);
      window.scrollTo(0, 0);
    }, 800);
  };

  useEffect(() => {
    const initAuth = async () => {
      try {
        if (typeof __initial_auth_token !== 'undefined' && __initial_auth_token) {
          await signInWithCustomToken(auth, __initial_auth_token);
        } else {
          await signInAnonymously(auth);
        }
      } catch (error) { console.error("Auth Error:", error); }
    };
    initAuth();

    const unsubscribe = onAuthStateChanged(auth, (u) => {
      if (u) {
        const savedProfile = localStorage.getItem('hassan_profile');
        if (savedProfile) {
          const profile = JSON.parse(savedProfile);
          setUser({ ...u, ...profile });
        } else {
          setUser(u);
        }
      } else {
        setUser(null);
      }
      setInitialLoading(false);
    });
    return () => unsubscribe();
  }, []);

  useEffect(() => {
    if (!user) return;
    
    const coursesRef = collection(db, 'artifacts', appId, 'public', 'data', 'courses');
    const unsubCourses = onSnapshot(coursesRef, (snapshot) => {
      const updatedCourses = { ...DEFAULT_COURSES };
      snapshot.forEach(doc => {
        updatedCourses[doc.id] = doc.data();
      });
      setCourses(updatedCourses);
    });

    let unsubUserStatus = () => {};
    if (user.studentPhone) {
        const userRef = doc(db, 'artifacts', appId, 'public', 'data', 'students', user.studentPhone);
        unsubUserStatus = onSnapshot(userRef, (docSnap) => {
            if (docSnap.exists()) {
                const cloudData = docSnap.data();
                setUser(prev => ({ ...prev, isActive: cloudData.isActive }));
                const currentProfile = JSON.parse(localStorage.getItem('hassan_profile') || '{}');
                localStorage.setItem('hassan_profile', JSON.stringify({ ...currentProfile, isActive: cloudData.isActive }));
            }
        });
    }

    let unsubStudents = () => {};
    if (user.isAdmin) {
      const studentsRef = collection(db, 'artifacts', appId, 'public', 'data', 'students');
      unsubStudents = onSnapshot(studentsRef, (snapshot) => {
        const list = [];
        snapshot.forEach(doc => list.push({ id: doc.id, ...doc.data() }));
        setAllStudents(list);
      });
    }

    return () => {
      unsubCourses();
      unsubStudents();
      unsubUserStatus();
    };
  }, [user?.uid, user?.isAdmin, user?.studentPhone]);

  const showToast = (msg) => {
    setMessage(msg);
    setTimeout(() => setMessage(''), 3000);
  };

  const handleLogin = async (e) => {
    e.preventDefault();
    const adminMatch = ADMINS.find(admin => 
      loginData.fullName === admin.name && 
      loginData.studentPhone === admin.phone
    );

    const profile = { 
      displayName: loginData.fullName, 
      studentPhone: loginData.studentPhone,
      parentPhone: loginData.parentPhone,
      email: loginData.email,
      grade: adminMatch ? adminMatch.grade : loginData.grade,
      isAdmin: !!adminMatch,
      isActive: !!adminMatch 
    };

    try {
      const studentRef = doc(db, 'artifacts', appId, 'public', 'data', 'students', profile.studentPhone);
      await setDoc(studentRef, { ...profile, lastLogin: new Date().toISOString() }, { merge: true });
      localStorage.setItem('hassan_profile', JSON.stringify(profile));
      setUser(prev => ({ ...prev, ...profile }));
      setShowLogin(false);
      showToast(profile.isAdmin ? "أهلاً يا عبقري.. المستر بيحبك 💙" : "متخفش هتقفل يا بطل 🚀");
    } catch (err) {
      showToast("حدث خطأ في التسجيل");
    }
  };

  const toggleStudentActivation = async (studentId, currentStatus) => {
    try {
      const studentRef = doc(db, 'artifacts', appId, 'public', 'data', 'students', studentId);
      await updateDoc(studentRef, { isActive: !currentStatus });
      showToast(currentStatus ? "تم إلغاء التفعيل" : "تم التفعيل بنجاح ✅");
    } catch (err) {
      showToast("حدث خطأ أثناء تغيير الحالة");
    }
  };

  const formatYoutubeUrl = (url) => {
    if (!url) return "";
    if (url.includes('youtu.be/')) return https://www.youtube.com/embed/${url.split('/').pop().split('?')[0]};
    if (url.includes('watch?v=')) return https://www.youtube.com/embed/${url.split('v=')[1].split('&')[0]};
    return url;
  };

  const openAdminEdit = (id) => {
    setActiveCourseId(id);
    setAdminLessons(courses[id].lessons || []);
    setShowAdminModal(true);
  };

  const saveLessons = async () => {
    try {
      const courseRef = doc(db, 'artifacts', appId, 'public', 'data', 'courses', activeCourseId);
      await setDoc(courseRef, { ...courses[activeCourseId], lessons: adminLessons }, { merge: true });
      setShowAdminModal(false);
      showToast("تم تحديث المنهج.. المستر بيحبك ✨");
    } catch (err) {
      showToast("فشل في الحفظ");
    }
  };

  const openCourse = (id) => {
    if (!user?.displayName) {
        setShowLogin(true);
        return;
    }
    if (!user.isActive && !user.isAdmin) {
        showToast("حسابك قيد المراجعة.. المستر بيحبك ❤️");
        return;
    }
    setActiveCourseId(id);
    setView('lesson-view');
    setCurrentLesson(courses[id].lessons?.[0]);
  };

  if (initialLoading) return <div className="h-screen flex items-center justify-center bg-white font-bold text-blue-600">جاري التحميل... المستر بيحبك ❤️</div>;

  return (
    <div className="min-h-screen bg-gray-50 flex flex-col md:flex-row font-sans" dir="rtl">
      {navLoading && (
        <div className="fixed inset-0 z-[1000] bg-blue-600 flex items-center justify-center text-white text-3xl font-black">
          متخفش هتقفل... ⏳
        </div>
      )}

      {message && (
        <div className="fixed top-5 left-1/2 -translate-x-1/2 z-[200] bg-slate-900 text-white px-8 py-4 rounded-2xl shadow-2xl animate-bounce text-center">
          {message}
        </div>
      )}

      {/* Interactive Floating Chat */}
      <div className="fixed bottom-6 left-6 z-[400] flex flex-col items-end">
        {isChatOpen && (
          <div className="mb-4 w-72 md:w-80 h-96 bg-white rounded-[2rem] shadow-2xl border overflow-hidden flex flex-col animate-in fade-in slide-in-from-bottom-5">
            <div className="bg-blue-600 p-4 text-white flex justify-between items-center">
              <span className="font-black text-sm">مساعدة المستر 💬</span>
              <button onClick={() => setIsChatOpen(false)} className="text-xl">×</button>
            </div>
            <div className="flex-1 overflow-y-auto p-4 space-y-3 bg-gray-50">
              {chatMessages.map((msg, i) => (
                <div key={i} className={flex ${msg.sender === 'user' ? 'justify-start' : 'justify-end'}}>
                  <div className={max-w-[80%] p-3 rounded-2xl text-xs font-bold shadow-sm ${msg.sender === 'user' ? 'bg-blue-100 text-blue-800 rounded-br-none' : 'bg-white text-slate-800 rounded-bl-none border border-gray-100'}}>
                    {msg.text}
                  </div>
                </div>
              ))}
              <div ref={chatEndRef} />
            </div>
            {chatStep < 3 ? (
              <form onSubmit={handleSendMessage} className="p-3 bg-white border-t flex gap-2">
                <input 
                  type="text" 
                  value={studentInput}
                  onChange={(e) => setStudentInput(e.target.value)}
                  placeholder="اكتب رسالتك..." 
                  className="flex-1 bg-gray-50 p-2 rounded-xl text-xs outline-none focus:ring-1 ring-blue-500"
                />
                <button type="submit" className="bg-blue-600 text-white p-2 rounded-xl">
                  <svg xmlns="http://www.w3.org/2000/svg" width="16" height="16" fill="currentColor" viewBox="0 0 16 16" className="rotate-180">
                    <path d="M15.854.146a.5.5 0 0 1 .11.54l-5.819 14.547a.75.75 0 0 1-1.329.124l-3.178-4.995L.643 7.184a.75.75 0 0 1 .124-1.33L15.314.037a.5.5 0 0 1 .54.11ZM6.636 10.07l2.761 4.338L14.13 2.576zm6.787-8.201L1.591 6.602l4.339 2.76z"/>
                  </svg>
                </button>
              </form>
            ) : (
              <div className="p-4 text-center">
                <a href="https://wa.me/201285304740" target="_blank" className="text-xs font-black text-blue-600 underline">اضغط هنا للانتقال للواتساب</a>
              </div>
            )}
          </div>
        )}
        <button 
          onClick={() => {
            if (!isChatOpen) {
              setIsChatOpen(true);
            } else {
              setIsChatOpen(false);
            }
          }} 
          className="bg-green-500 text-white p-4 rounded-full shadow-2xl hover:scale-110 active:scale-95 transition-all flex items-center justify-center group"
        >
          <svg xmlns="http://www.w3.org/2000/svg" width="28" height="28" fill="currentColor" viewBox="0 0 16 16">
            <path d="M13.601 2.326A7.854 7.854 0 0 0 7.994 0C3.627 0 .068 3.558.064 7.926c0 1.399.366 2.76 1.057 3.965L0 16l4.204-1.102a7.933 7.933 0 0 0 3.79.965h.004c4.368 0 7.926-3.558 7.93-7.93A7.898 7.898 0 0 0 13.6 2.326zM7.994 14.521a6.573 6.573 0 0 1-3.356-.92l-.24-.144-2.494.654.666-2.433-.156-.251a6.56 6.56 0 0 1-1.007-3.505c0-3.626 2.957-6.584 6.591-6.584a6.56 6.56 0 0 1 4.66 1.931 6.557 6.557 0 0 1 1.928 4.66c-.004 3.639-2.961 6.592-6.592 6.592zm3.615-4.934c-.197-.099-1.17-.578-1.353-.646-.182-.065-.315-.099-.445.099-.133.197-.513.646-.627.775-.114.133-.232.148-.43.05-.197-.1-.836-.308-1.592-.985-.59-.525-.985-1.175-1.103-1.372-.114-.198-.011-.304.088-.403.087-.088.197-.232.296-.346.1-.114.133-.198.198-.33.065-.134.034-.248-.015-.347-.05-.099-.445-1.076-.612-1.47-.16-.389-.323-.335-.445-.34-.114-.007-.247-.007-.38-.007a.729.729 0 0 0-.529.247c-.182.198-.691.677-.691 1.654 0 .977.71 1.916.81 2.049.098.133 1.394 2.132 3.383 2.992.47.205.84.326 1.129.418.475.152.904.129 1.246.08.38-.058 1.171-.48 1.338-.943.164-.464.164-.86.114-.943-.049-.084-.182-.133-.38-.232z"/>
          </svg>
        </button>
      </div>

      {/* Sidebar */}
      <nav className="w-full md:w-64 bg-slate-950 text-white p-6 flex flex-col shadow-2xl">
        <div className="mb-10 text-center">
          <h1 className="text-2xl font-black text-blue-500 italic">H. BAHRE</h1>
          <p className="text-[10px] text-slate-400 mt-2">المستر بيحبك ❤️</p>
        </div>

        <div className="flex flex-col gap-2 flex-grow">
          <button onClick={() => navigateTo('home')} className={p-4 rounded-2xl text-right transition-all ${view === 'home' ? 'bg-blue-600' : 'hover:bg-slate-900'}}>🏠 الرئيسية</button>
          <button onClick={() => navigateTo('courses')} className={p-4 rounded-2xl text-right transition-all ${view === 'courses' ? 'bg-blue-600' : 'hover:bg-slate-900'}}>📚 المناهج</button>
          {user?.isAdmin && (
            <button onClick={() => navigateTo('students-data')} className={p-4 rounded-2xl text-right transition-all ${view === 'students-data' ? 'bg-blue-600' : 'hover:bg-slate-900'}}>👥 سجل الطلاب</button>
          )}
          
          <div className="mt-auto border-t border-slate-800 pt-6">
            {user?.displayName ? (
              <div className="text-center">
                <p className="text-xs text-blue-400 mb-2 font-bold">متخفش هتقفل يا {user.displayName.split(' ')[0]}</p>
                <button onClick={() => { localStorage.removeItem('hassan_profile'); setUser(null); navigateTo('home'); }} className="text-red-400 text-xs font-bold">تسجيل الخروج</button>
              </div>
            ) : (
              <button onClick={() => setShowLogin(true)} className="w-full bg-blue-600 p-4 rounded-2xl font-black">تسجيل دخول</button>
            )}
          </div>
        </div>
      </nav>

      {/* Main Content */}
      <main className="flex-1 p-6 md:p-10 overflow-y-auto relative">
        <div className="absolute top-10 left-10 opacity-10 pointer-events-none select-none text-4xl font-black rotate-12">متخفش هتقفل</div>
        <div className="absolute bottom-10 right-10 opacity-10 pointer-events-none select-none text-4xl font-black -rotate-12">المستر بيحبك</div>

        {view === 'home' && (
          <div className="max-w-6xl mx-auto">
            <div className="bg-gradient-to-r from-blue-600 to-indigo-700 p-10 rounded-[3rem] text-white mb-10 shadow-2xl relative overflow-hidden">
               <h2 className="text-4xl font-black mb-4">جاهز للتقفيل؟ 🚀</h2>
               <p className="text-blue-100 font-bold">كل اللي محتاجه عشان تبقى الأول في الرياضيات هنا.</p>
               <div className="absolute -bottom-5 -right-5 text-9xl opacity-10 font-black">BAHRE</div>
            </div>
            
            <h3 className="text-2xl font-black mb-6 text-slate-800">الكورسات التأسيسية</h3>
            <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
              <CourseCard 
                course={courses['fd']} 
                isAdmin={user?.isAdmin} 
                onOpen={() => openCourse('fd')}
                onEdit={() => openAdminEdit('fd')}
              />
            </div>
          </div>
        )}

        {view === 'courses' && (
          <div className="max-w-6xl mx-auto">
            <h2 className="text-3xl font-black mb-8 text-slate-800">اختر مرحلتك الدراسية 🎓</h2>
            <div className="grid grid-cols-1 md:grid-cols-3 gap-8">
              {['prep1', 'prep2', 'prep3'].map(id => (
                <CourseCard 
                  key={id} 
                  course={courses[id]} 
                  isAdmin={user?.isAdmin} 
                  onOpen={() => openCourse(id)}
                  onEdit={() => openAdminEdit(id)}
                />
              ))}
            </div>
          </div>
        )}

        {view === 'lesson-view' && activeCourseId && (
          <div className="max-w-5xl mx-auto">
            <button onClick={() => navigateTo('courses')} className="mb-6 text-blue-600 font-bold">← العودة للمناهج</button>
            <div className="bg-white p-6 rounded-[2.5rem] shadow-xl border">
              <h2 className="text-2xl font-black mb-6 text-slate-800">{currentLesson?.name || "اختر درساً للبدء"}</h2>
              <div className="aspect-video bg-black rounded-3xl overflow-hidden shadow-inner">
                {currentLesson ? (
                  <iframe src={currentLesson.url} className="w-full h-full" allowFullScreen />
                ) : (
                  <div className="h-full flex flex-col items-center justify-center text-white">
                    <span className="text-6xl mb-4 text-blue-400">🔭</span>
                    <p className="font-bold">قريباً سيتم إضافة الدروس.. متخفش هتقفل!</p>
                  </div>
                )}
              </div>
              <div className="mt-8">
                <h4 className="font-black mb-4 text-slate-700">دروس المنهج:</h4>
                <div className="grid grid-cols-1 gap-2">
                  {courses[activeCourseId].lessons?.map((l, i) => (
                    <button 
                      key={i} 
                      onClick={() => setCurrentLesson(l)}
                      className={p-4 rounded-xl text-right transition-all font-bold ${currentLesson?.url === l.url ? 'bg-blue-600 text-white shadow-lg' : 'bg-gray-50 hover:bg-gray-100 text-slate-700'}}
                    >
                      {i + 1}. {l.name}
                    </button>
                  ))}
                </div>
              </div>
            </div>
          </div>
        )}

        {view === 'students-data' && user?.isAdmin && (
           <div className="max-w-6xl mx-auto">
             <h2 className="text-3xl font-black mb-6 text-slate-800">المتفوقين المستقبليين 🌟</h2>
             <div className="bg-white rounded-3xl border shadow-sm overflow-hidden overflow-x-auto">
                <table className="w-full text-right">
                  <thead className="bg-slate-50 border-b">
                    <tr>
                      <th className="p-4 font-black">الطالب</th>
                      <th className="p-4 font-black">الصف</th>
                      <th className="p-4 font-black text-center">الحالة</th>
                      <th className="p-4 font-black text-center">تغيير</th>
                    </tr>
                  </thead>
                  <tbody>
                    {allStudents.map(s => (
                      <tr key={s.id} className="border-b hover:bg-blue-50/50">
                        <td className="p-4">
                            <div className="font-bold text-slate-800">{s.displayName}</div>
                            <div className="text-[10px] text-slate-400">{s.studentPhone}</div>
                        </td>
                        <td className="p-4 text-slate-600 font-medium">{s.grade}</td>
                        <td className="p-4 text-center">
                            <span className={px-3 py-1 rounded-full text-[10px] font-black ${s.isActive ? 'bg-green-100 text-green-700' : 'bg-red-100 text-red-700'}}>
                                {s.isActive ? 'مفعل' : 'معطل'}
                            </span>
                        </td>
                        <td className="p-4 text-center">
                            <button 
                                onClick={() => toggleStudentActivation(s.id, s.isActive)}
                                className={text-xs font-black underline ${s.isActive ? 'text-red-500' : 'text-blue-600'}}
                            >
                                {s.isActive ? 'تعطيل' : 'تفعيل'}
                            </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
             </div>
           </div>
        )}
      </main>

      {/* Login Modal */}
      {showLogin && (
        <div className="fixed inset-0 z-[500] bg-black/70 backdrop-blur-md flex items-center justify-center p-4">
          <div className="bg-white w-full max-w-md p-8 rounded-[3rem] shadow-2xl relative">
            <h2 className="text-2xl font-black text-center mb-6 text-slate-800">أهلاً بك يا بطل</h2>
            <form onSubmit={handleLogin} className="flex flex-col gap-4">
              <input type="text" placeholder="الاسم رباعي" required className="p-4 bg-gray-50 border rounded-2xl font-bold" value={loginData.fullName} onChange={e => setLoginData({...loginData, fullName: e.target.value})} />
              <select required className="p-4 bg-gray-50 border rounded-2xl font-bold text-slate-600" value={loginData.grade} onChange={e => setLoginData({...loginData, grade: e.target.value})}>
                <option value="">اختر صفك الدراسي</option>
                <option value="الأول الإعدادي">الأول الإعدادي</option>
                <option value="الثاني الإعدادي">الثاني الإعدادي</option>
                <option value="الثالث الإعدادي">الثالث الإعدادي</option>
                <option value="تأسيس">كورس التأسيس</option>
              </select>
              <input type="email" placeholder="البريد الإلكتروني" required className="p-4 bg-gray-50 border rounded-2xl font-bold" value={loginData.email} onChange={e => setLoginData({...loginData, email: e.target.value})} />
              <div className="grid grid-cols-2 gap-2">
                <input type="tel" placeholder="رقمك" required maxLength={11} className="p-4 bg-gray-50 border rounded-2xl text-center font-bold" value={loginData.studentPhone} onChange={e => setLoginData({...loginData, studentPhone: e.target.value})} />
                <input type="tel" placeholder="رقم ولي الأمر" required maxLength={11} className="p-4 bg-gray-50 border rounded-2xl text-center font-bold" value={loginData.parentPhone} onChange={e => setLoginData({...loginData, parentPhone: e.target.value})} />
              </div>
              <button className="bg-blue-600 text-white p-4 rounded-2xl font-black mt-2 shadow-xl shadow-blue-200 hover:bg-blue-700 transition-colors">ابدأ التعلم الآن</button>
              <button type="button" onClick={() => setShowLogin(false)} className="text-slate-400 text-sm">إلغاء</button>
            </form>
          </div>
        </div>
      )}

      {/* Admin Modal */}
      {showAdminModal && user?.isAdmin && (
        <div className="fixed inset-0 z-[600] bg-slate-950/90 flex items-center justify-center p-4">
          <div className="bg-white w-full max-w-2xl p-8 rounded-[2.5rem] max-h-[90vh] flex flex-col shadow-2xl">
            <div className="flex justify-between items-center mb-6">
              <h3 className="text-2xl font-black text-slate-800">تعديل المنهج ✍️</h3>
              <button onClick={() => setAdminLessons([...adminLessons, { name: '', url: '' }])} className="bg-green-50 text-green-600 px-4 py-2 rounded-xl font-bold">+ درس جديد</button>
            </div>
            <div className="flex-1 overflow-y-auto space-y-4">
              {adminLessons.map((l, idx) => (
                <div key={idx} className="p-4 bg-gray-50 rounded-2xl border relative flex flex-col gap-2">
                  <button onClick={() => setAdminLessons(prev => prev.filter((_, i) => i !== idx))} className="absolute top-2 left-2 text-red-500">🗑️</button>
                  <input className="p-3 border rounded-xl font-bold" placeholder="عنوان الدرس" value={l.name} onChange={e => { const n = [...adminLessons]; n[idx].name = e.target.value; setAdminLessons(n); }} />
                  <input className="p-3 border rounded-xl text-xs" placeholder="رابط يوتيوب" value={l.url} onBlur={e => { const n = [...adminLessons]; n[idx].url = formatYoutubeUrl(e.target.value); setAdminLessons(n); }} />
                </div>
              ))}
            </div>
            <div className="flex gap-4 pt-6 border-t mt-6">
              <button onClick={saveLessons} className="flex-1 bg-blue-600 text-white p-4 rounded-2xl font-black">حفظ</button>
              <button onClick={() => setShowAdminModal(false)} className="bg-gray-100 p-4 rounded-2xl font-black">إغلاق</button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

function CourseCard({ course, isAdmin, onOpen, onEdit }) {
  if (!course) return null;
  return (
    <div className="bg-white rounded-[2rem] overflow-hidden border shadow-sm hover:shadow-2xl transition-all relative group">
      {isAdmin && (
        <button onClick={onEdit} className="absolute top-4 left-4 z-20 bg-white/90 backdrop-blur p-2 rounded-xl shadow-lg text-blue-600 font-black text-xs hover:bg-blue-600 hover:text-white transition-all">
          ⚙️ تعديل
        </button>
      )}
      <div className="h-44 overflow-hidden relative">
        <img src={course.img} className="w-full h-full object-cover group-hover:scale-110 transition-transform duration-700" alt={course.title} />
        <div className="absolute inset-0 bg-gradient-to-t from-slate-900/60 to-transparent"></div>
      </div>
      <div className="p-6">
        <h3 className="font-black text-lg mb-4 text-slate-800">{course.title}</h3>
        <button onClick={onOpen} className="w-full bg-slate-900 text-white p-4 rounded-2xl font-black group-hover:bg-blue-600 transition-all shadow-lg">
          دخول المنهج
        </button>
      </div>
    </div>
  );
}